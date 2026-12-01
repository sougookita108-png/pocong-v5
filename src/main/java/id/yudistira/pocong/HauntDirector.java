package id.yudistira.pocong;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * "Sutradara" teror: tiap malam mengatur kejadian untuk tiap pemain di Overworld.
 *  - chat palsu "aku di belakang mu" (padahal tidak ada siapa-siapa) + langkah kaki di belakang
 *  - pocong tiba-tiba muncul tepat di depan mata saat pemain berjalan, lalu jumpscare
 *  - pocong ngintip dari kejauhan; kalau terus ditatap -> mengejar dengan melompat
 *  - pocong ngintip saat pemain tidur, makin dekat, lalu jumpscare
 */
public final class HauntDirector {
	private HauntDirector() {}

	private static final RandomSource RNG = RandomSource.create();
	private static final Map<UUID, PlayerHaunt> DATA = new HashMap<>();
	private static final List<Scheduled> TASKS = new ArrayList<>();

	private static final class PlayerHaunt {
		int cooldown = seconds(PocongConfig.FIRST_EVENT_MIN_SECONDS, PocongConfig.FIRST_EVENT_MAX_SECONDS);
		UUID active;
		int followUp = -1;        // hitung mundur pocong susulan setelah chat palsu (-1 = tidak ada)
		int followWait = 0;
		boolean wasSleeping;
		boolean sleepRoll;
		boolean survived;         // baru selamat dari kutukan -> cooldown dikali
		boolean hasLast;
		double lastX, lastZ, speed;
	}

	private record Scheduled(long runAt, Runnable task) {}

	/** Dipanggil PocongEntity saat pemain selamat dari kutukan. */
	public static void markSurvived(UUID id) {
		PlayerHaunt d = DATA.get(id);
		if (d != null) d.survived = true;
	}

	private static int seconds(int min, int max) {
		return (min + RNG.nextInt(Math.max(1, max - min + 1))) * 20;
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(HauntDirector::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("pocong")
						.requires(src -> src.hasPermission(2))
						.then(Commands.literal("chat").executes(c -> command(c, "chat")))
						.then(Commands.literal("front").executes(c -> command(c, "front")))
						.then(Commands.literal("peek").executes(c -> command(c, "peek")))
						.then(Commands.literal("glimpse").executes(c -> command(c, "glimpse")))
						.then(Commands.literal("chase").executes(c -> command(c, "chase")))
						.then(Commands.literal("sleep").executes(c -> command(c, "sleep")))
						.then(Commands.literal("maut").executes(c -> command(c, "maut")))
						.then(Commands.literal("clear").executes(c -> command(c, "clear")))));
	}

	// ------------------------------------------------------------------ tick

	private static void schedule(MinecraftServer server, int delayTicks, Runnable task) {
		TASKS.add(new Scheduled(server.getTickCount() + delayTicks, task));
	}

	private static void tick(MinecraftServer server) {
		long now = server.getTickCount();
		if (!TASKS.isEmpty()) {
			List<Runnable> due = new ArrayList<>();
			Iterator<Scheduled> it = TASKS.iterator();
			while (it.hasNext()) {
				Scheduled s = it.next();
				if (s.runAt() <= now) {
					due.add(s.task());
					it.remove();
				}
			}
			for (Runnable r : due) {
				try {
					r.run();
				} catch (Exception ignored) {
					// pemain mungkin sudah keluar; abaikan
				}
			}
		}

		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			tickPlayer(p);
		}

		if (now % 1200 == 0) {
			DATA.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
		}
	}

	private static boolean isNight(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) return false;
		long t = level.getDayTime() % 24000L;
		return t >= 12600L && t <= 23400L;
	}

	private static void tickPlayer(ServerPlayer p) {
		PlayerHaunt d = DATA.computeIfAbsent(p.getUUID(), k -> new PlayerHaunt());

		// kecepatan jalan (blok/tick), dihaluskan
		if (d.hasLast) {
			double dx = p.getX() - d.lastX, dz = p.getZ() - d.lastZ;
			d.speed = d.speed * 0.8 + Math.sqrt(dx * dx + dz * dz) * 0.2;
		}
		d.lastX = p.getX();
		d.lastZ = p.getZ();
		d.hasLast = true;

		if (!(p.level() instanceof ServerLevel level)) return;
		if (!p.isAlive() || p.isSpectator() || p.isCreative()) return;
		if (!isNight(level)) {
			d.followUp = -1;
			d.wasSleeping = false;
			// fajar: pocong hilang (kecuali yang sedang menjalankan kutukan)
			if (d.active != null) {
				Entity old = level.getEntity(d.active);
				if (old instanceof PocongEntity pe && pe.isAlive()) {
					if (pe.getPocongState() != PocongEntity.STATE_CURSE) {
						pe.vanish(true);
						d.active = null;
					}
				} else {
					d.active = null;
				}
			}
			return;
		}

		if (d.cooldown > 0) d.cooldown--;

		// masih ada pocong aktif untuk pemain ini?
		if (d.active != null) {
			Entity e = level.getEntity(d.active);
			if (e instanceof PocongEntity pe && pe.isAlive()) return;
			d.active = null;
			int cd = seconds(PocongConfig.ENCOUNTER_COOLDOWN_MIN_SECONDS, PocongConfig.ENCOUNTER_COOLDOWN_MAX_SECONDS);
			if (d.survived) {
				cd *= PocongConfig.SURVIVE_COOLDOWN_MULT;
				d.survived = false;
			}
			d.cooldown = Math.max(d.cooldown, cd);
		}

		// ---- sedang tidur ----
		if (p.isSleeping()) {
			if (!d.wasSleeping) {
				d.wasSleeping = true;
				d.sleepRoll = RNG.nextDouble() < PocongConfig.SLEEP_EVENT_CHANCE;
			}
			if (d.sleepRoll && p.getSleepTimer() >= 6) {
				d.sleepRoll = false;
				if (startSleep(p, level, d)) {
					d.cooldown = seconds(PocongConfig.EVENT_MIN_SECONDS, PocongConfig.EVENT_MAX_SECONDS);
				}
			}
			return;
		}
		d.wasSleeping = false;

		boolean walking = d.speed > PocongConfig.WALK_SPEED;

		// ---- susulan setelah chat palsu: pocong di depan mata saat jalan ----
		if (d.followUp >= 0) {
			if (d.followUp > 0) {
				d.followUp--;
			} else if (walking) {
				d.followUp = -1;
				if (startFront(p, level, d)) {
					d.cooldown = seconds(PocongConfig.EVENT_MIN_SECONDS, PocongConfig.EVENT_MAX_SECONDS);
					return;
				}
			} else if (++d.followWait > 600) {
				d.followUp = -1;
			}
		}

		if (d.cooldown > 0) return;

		int roll = RNG.nextInt(100);
		boolean ok;
		if (roll < PocongConfig.WEIGHT_CHAT) {
			fakeChat(p, level, d);
			ok = true;
		} else if (roll < PocongConfig.WEIGHT_CHAT + PocongConfig.WEIGHT_FRONT && walking) {
			ok = startFront(p, level, d) || startPeek(p, level, d);
		} else {
			ok = startPeek(p, level, d);
		}
		d.cooldown = ok ? seconds(PocongConfig.EVENT_MIN_SECONDS, PocongConfig.EVENT_MAX_SECONDS) : 10 * 20;
	}

	// ------------------------------------------------------------------ kejadian

	/** Chat palsu + langkah kaki di belakang. Tidak ada siapa-siapa di sana. */
	private static void fakeChat(ServerPlayer p, ServerLevel level, PlayerHaunt d) {
		String text = PocongConfig.CHAT_LINES[RNG.nextInt(PocongConfig.CHAT_LINES.length)];
		String sender = RNG.nextBoolean() ? p.getGameProfile().getName() : "Pocong";
		p.sendSystemMessage(Component.literal("<" + sender + "> " + text));

		MinecraftServer server = level.getServer();
		double[] dists = {5.0, 3.5, 2.0};
		for (int i = 0; i < dists.length; i++) {
			final double dist = dists[i];
			schedule(server, 25 + i * 9, () -> {
				Vec3 b = HauntSpots.behind(p, dist);
				level.playSound(null, b.x, b.y, b.z, SoundEvents.WOOL_STEP, SoundSource.HOSTILE, 1.4f, 0.55f);
				level.playSound(null, b.x, b.y, b.z, SoundEvents.WOOL_FALL, SoundSource.HOSTILE, 0.9f, 0.5f);
			});
		}
		if (RNG.nextDouble() < PocongConfig.CHAT_FOLLOWUP_CHANCE) {
			d.followUp = 20 * (8 + RNG.nextInt(13));
			d.followWait = 0;
		}
	}

	/** Pocong tiba-tiba di depan mata, lalu jumpscare. */
	private static boolean startFront(ServerPlayer p, ServerLevel level, PlayerHaunt d) {
		return startFront(p, level, d, true);
	}

	private static boolean startFront(ServerPlayer p, ServerLevel level, PlayerHaunt d, boolean auto) {
		if (auto && PocongEntity.isSafeSpot(level, p)) return false;
		Vec3 s = HauntSpots.findFrontSpot(level, p, new double[] {3.0, 2.6, 2.2});
		if (s == null) return false;
		PocongEntity e = PocongEntity.spawn(level, s, PocongEntity.STATE_AMBUSH, p);
		d.active = e.getUUID();
		return true;
	}

	/** Pocong ngintip dari kejauhan. */
	private static boolean startPeek(ServerPlayer p, ServerLevel level, PlayerHaunt d) {
		return startPeek(p, level, d, true, false);
	}

	private static boolean startPeek(ServerPlayer p, ServerLevel level, PlayerHaunt d, boolean auto, boolean forceGlimpse) {
		if (auto && PocongEntity.isSafeSpot(level, p)) return false;
		Vec3 s = HauntSpots.findPeekSpot(level, p, PocongConfig.PEEK_MIN_DIST, PocongConfig.PEEK_MAX_DIST,
				70.0, true, RNG);
		if (s == null) return false;
		PocongEntity e = PocongEntity.spawn(level, s, PocongEntity.STATE_PEEK, p);
		if (forceGlimpse || (auto && RNG.nextDouble() < PocongConfig.GLIMPSE_CHANCE)) e.setGlimpse(true);
		d.active = e.getUUID();
		return true;
	}

	/** Pocong ngintip pemain yang sedang tidur. */
	private static boolean startSleep(ServerPlayer p, ServerLevel level, PlayerHaunt d) {
		Vec3 s = HauntSpots.findAroundBed(level, p, 4.5);
		if (s == null) s = HauntSpots.findAroundBed(level, p, 3.0);
		if (s == null) return false;
		PocongEntity e = PocongEntity.spawn(level, s, PocongEntity.STATE_BEDSIDE, p);
		d.active = e.getUUID();
		return true;
	}

	// ------------------------------------------------------------------ perintah uji (op)

	private static int command(CommandContext<CommandSourceStack> ctx, String what) throws CommandSyntaxException {
		CommandSourceStack src = ctx.getSource();
		ServerPlayer p = src.getPlayerOrException();
		if (!(p.level() instanceof ServerLevel level)) return 0;
		PlayerHaunt d = DATA.computeIfAbsent(p.getUUID(), k -> new PlayerHaunt());

		if (d.active != null) {
			Entity old = level.getEntity(d.active);
			if (old != null) old.discard();
			d.active = null;
		}

		boolean ok = true;
		switch (what) {
			case "chat" -> fakeChat(p, level, d);
			case "front" -> ok = startFront(p, level, d, false);
			case "peek" -> ok = startPeek(p, level, d, false, false);
			case "glimpse" -> ok = startPeek(p, level, d, false, true);
			case "sleep" -> {
				if (!p.isSleeping()) {
					src.sendFailure(Component.literal("Kamu harus sedang tidur di ranjang (malam hari, buka chat dari layar tidur)."));
					return 0;
				}
				ok = startSleep(p, level, d);
			}
			case "chase" -> {
				Vec3 s = HauntSpots.findPeekSpot(level, p, 14.0, 20.0, 180.0, false, RNG);
				if (s == null) {
					ok = false;
				} else {
					PocongEntity e = PocongEntity.spawn(level, s, PocongEntity.STATE_PEEK, p);
					e.forceChase(p);
					d.active = e.getUUID();
				}
			}
			case "maut" -> {
				Vec3 s = HauntSpots.findFrontSpot(level, p, new double[] {4.0, 3.5, 3.0});
				if (s == null) {
					ok = false;
				} else {
					PocongEntity e = PocongEntity.spawn(level, s, PocongEntity.STATE_PEEK, p);
					e.forceCurse(p);
					d.active = e.getUUID();
				}
			}
			case "clear" -> {
				d.followUp = -1;
				src.sendSuccess(() -> Component.literal("Pocong dibersihkan."), false);
				return 1;
			}
			default -> ok = false;
		}
		if (!ok) {
			src.sendFailure(Component.literal("Tidak menemukan tempat yang cocok untuk pocong di sini. Coba pindah lokasi."));
			return 0;
		}
		src.sendSuccess(() -> Component.literal("Pocong: " + what), false);
		return 1;
	}
}
