package id.yudistira.pocong;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Pocong horor. Tidak punya AI mob biasa; dikendalikan state machine:
 *  PEEK    - berdiri diam jauh, ngintip. Kalau terus ditatap -> CHASE. Kalau pemain membuang muka -> teleport mendekat.
 *  CHASE   - mengejar dengan LOMPAT (bukan teleport). Kena -> jumpscare.
 *  AMBUSH  - muncul tiba-tiba di depan mata, lalu jumpscare.
 *  BEDSIDE - mengintip pemain yang tidur, makin dekat (teleport), lalu jumpscare + pemain dibangunkan.
 *  SCARED  - sesudah jumpscare: diam menatap lalu menghilang.
 */
public class PocongEntity extends Monster {
	public static final int STATE_PEEK = 0;
	public static final int STATE_CHASE = 1;
	public static final int STATE_AMBUSH = 2;
	public static final int STATE_BEDSIDE = 3;
	public static final int STATE_SCARED = 4;
	/** Kutukan maut: pemain mati kalau tidak memenuhi salah satu syarat selamat sebelum waktu habis. */
	public static final int STATE_CURSE = 5;

	private static final EntityDataAccessor<Integer> DATA_STATE =
			SynchedEntityData.defineId(PocongEntity.class, EntityDataSerializers.INT);

	private static final double STARE_DOT = 0.965;  // menatap langsung (~15 derajat)
	private static final double VIEW_DOT = 0.80;    // masih ada di sudut pandang

	private UUID targetId;
	private int stateTicks;
	private int orphanTicks;
	private int stareTicks;
	private int lookAwayTicks;
	private int hopCooldown;
	private boolean wasOnGround = true;
	private int stuckCheck;
	private Vec3 stuckPos = Vec3.ZERO;
	private int stuckStrikes;
	private int curseTicks;
	private int gazeBreak;
	private int lightBreak;
	private int warkopBreak;
	private boolean warkopNear;
	private int fireBreak;
	private boolean fireNear;
	private int doaCount;
	private int doaCooldown;
	private int lastPhase = -1;
	private volatile String pendingDoa;
	private boolean glimpse;
	private int noiseTicks;
	private int safeTicks;
	private boolean safeNow;
	private double lastCheckDist = -1;

	/** Pocong "sekilas": muncul, kalau ditatap sebentar langsung hilang, tidak pernah mengejar. */
	public void setGlimpse(boolean g) {
		this.glimpse = g;
	}

	/** Zona aman: cahaya terang, dekat NPC warkop, atau dekat api unggun menyala. */
	public static boolean isSafeSpot(ServerLevel level, ServerPlayer p) {
		if (level.getBrightness(LightLayer.BLOCK, p.blockPosition()) >= PocongConfig.CURSE_LIGHT_LEVEL) return true;
		AABB box = p.getBoundingBox().inflate(PocongConfig.CURSE_WARKOP_RADIUS);
		if (!level.getEntitiesOfClass(Entity.class, box,
				en -> "warkop".equals(BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).getNamespace())).isEmpty()) return true;
		return campfireNear(level, p.blockPosition());
	}

	/** Kutukan yang sedang berjalan, per pemain (dipakai pendengar chat untuk ritual doa). */
	private static final Map<UUID, PocongEntity> ACTIVE_CURSES = new ConcurrentHashMap<>();

	/** Dipanggil dari chat pemain. Kalau pemain sedang dikutuk dan kata cocok, doa dihitung di tick berikutnya. */
	public static void onPlayerChat(ServerPlayer p, String text) {
		PocongEntity e = ACTIVE_CURSES.get(p.getUUID());
		if (e == null || e.isRemoved()) return;
		String t = text.toLowerCase(java.util.Locale.ROOT);
		for (String w : PocongConfig.CURSE_DOA_WORDS) {
			if (t.contains(w)) {
				e.pendingDoa = w;
				return;
			}
		}
	}

	public PocongEntity(EntityType<? extends PocongEntity> type, Level level) {
		super(type, level);
		this.xpReward = 10;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 30.0)
				.add(Attributes.MOVEMENT_SPEED, 0.22)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_STATE, STATE_PEEK);
	}

	public int getPocongState() {
		return this.entityData.get(DATA_STATE);
	}

	private void setPocongState(int state) {
		this.entityData.set(DATA_STATE, state);
		this.stateTicks = 0;
	}

	/** Spawn pocong untuk seorang pemain. */
	public static PocongEntity spawn(ServerLevel level, Vec3 pos, int state, ServerPlayer target) {
		PocongEntity e = new PocongEntity(PocongMod.POCONG, level);
		e.moveTo(pos.x, pos.y, pos.z, 0.0f, 0.0f);
		e.targetId = target.getUUID();
		e.setPocongState(state);
		e.faceEntity(target);
		level.addFreshEntity(e);
		return e;
	}

	/** Dipakai perintah /pocong chase. */
	public void forceChase(ServerPlayer p) {
		this.targetId = p.getUUID();
		startChase(p);
	}

	/** Dipakai perintah /pocong maut. */
	public void forceCurse(ServerPlayer p) {
		this.targetId = p.getUUID();
		startCurse(p);
	}

	// ------------------------------------------------------------------ server tick

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			return;
		}
		this.stateTicks++;

		ServerPlayer target = resolveTarget();
		if (target == null) {
			if (++orphanTicks > 100) this.discard();
			return;
		}
		orphanTicks = 0;

		if (stateTicks % 10 == 0) safeNow = isSafeSpot((ServerLevel) this.level(), target);

		switch (getPocongState()) {
			case STATE_PEEK -> tickPeek(target);
			case STATE_CHASE -> tickChase(target);
			case STATE_AMBUSH -> tickAmbush(target);
			case STATE_BEDSIDE -> tickBedside(target);
			case STATE_SCARED -> tickScared(target);
			case STATE_CURSE -> tickCurse(target);
			default -> { }
		}
		this.wasOnGround = this.onGround();
	}

	private ServerPlayer resolveTarget() {
		if (targetId != null) {
			Player p = this.level().getPlayerByUUID(targetId);
			if (p instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && sp.level() == this.level()) {
				return sp;
			}
			return null;
		}
		Player near = this.level().getNearestPlayer(this, 64.0);
		if (near instanceof ServerPlayer sp) {
			targetId = sp.getUUID();
			return sp;
		}
		return null;
	}

	// ---- PEEK ----
	private void tickPeek(ServerPlayer p) {
		freeze();
		faceEntity(p);
		double dist = this.distanceTo(p);
		boolean staring = HauntSpots.isLookingAt(p, this, STARE_DOT);
		boolean inView = HauntSpots.isLookingAt(p, this, VIEW_DOT);
		if (lastCheckDist < 0) lastCheckDist = dist;

		if (staring) {
			stareTicks++;
			lookAwayTicks = 0;
			// detak jantung makin cepat saat ditatap
			if (stareTicks == 12 || (stareTicks > 12 && stareTicks % 16 == 0)) {
				playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.6f, 0.9f);
			}
		} else {
			if (stareTicks > 0) stareTicks--;
			if (!inView) lookAwayTicks++;
		}

		// kemunculan sekilas: ditatap sebentar -> melenyap, tidak mengejar
		if (glimpse) {
			if (stareTicks >= PocongConfig.GLIMPSE_STARE_TICKS) {
				playToPlayer(p, SoundEvents.ENDERMAN_STARE, 1.2f, 0.6f);
				vanish(true);
			} else if (stateTicks > PocongConfig.GLIMPSE_LIFETIME_TICKS) {
				vanish(false);
			}
			return;
		}

		// zona aman: mendekat sampai batas, berdiri menatap, lalu hilang
		if (safeNow) {
			stareTicks = 0;
			if (dist > PocongConfig.SAFE_STOP_DIST + 0.5) {
				if (!inView) creep(p);
			} else if (++safeTicks > PocongConfig.SAFE_LINGER_TICKS) {
				vanish(true);
			}
			return;
		}
		safeTicks = 0;

		// berisik: lari dekat pocong
		if (p.isSprinting() && dist < PocongConfig.NOISE_RANGE) noiseTicks++;
		else if (noiseTicks > 0) noiseTicks--;

		if (stareTicks >= PocongConfig.STARE_TICKS_TO_CHASE || dist < PocongConfig.AGGRO_RANGE
				|| noiseTicks >= PocongConfig.NOISE_TICKS) {
			startChase(p);
			return;
		}

		// merayap pelan hanya saat tidak ditatap
		if (!inView) creep(p);

		// cadangan kalau macet (tidak makin dekat): pindah ke titik lain
		if (lookAwayTicks >= PocongConfig.RELOCATE_AFTER_LOOKAWAY_TICKS) {
			lookAwayTicks = 0;
			boolean progressed = lastCheckDist - dist >= 3.0;
			lastCheckDist = dist;
			if (!progressed) {
				relocate(p, dist);
				lastCheckDist = -1;
			}
		}
		if (stateTicks > PocongConfig.PEEK_LIFETIME_TICKS) {
			vanish(false);
		}
	}

	/** Berjalan pelan ke arah pemain memakai fisika biasa (bisa naik 1 blok dengan loncat kecil). */
	private void creep(ServerPlayer p) {
		Vec3 to = p.position().subtract(this.position());
		double hd = Math.sqrt(to.x * to.x + to.z * to.z);
		if (hd < 0.5) return;
		double vy = this.getDeltaMovement().y;
		if (this.onGround() && this.horizontalCollision) vy = 0.42;
		this.setDeltaMovement(to.x / hd * PocongConfig.CREEP_SPEED, vy, to.z / hd * PocongConfig.CREEP_SPEED);
		this.hasImpulse = true;
	}

	/** Teleport ke titik ngintip lain, sedikit lebih dekat (hanya saat tidak ditatap). */
	private void relocate(ServerPlayer p, double dist) {
		double min = Math.max(10.0, dist - 6.0);
		double max = Math.max(min + 4.0, dist - 1.0);
		Vec3 s = HauntSpots.findPeekSpot((ServerLevel) this.level(), p, min, max, 80.0, true, this.random);
		lookAwayTicks = 0;
		if (s == null) {
			return;
		}
		blinkTo(s);
		stareTicks = 0;
	}

	private void startChase(ServerPlayer p) {
		setPocongState(STATE_CHASE);
		stareTicks = 0;
		hopCooldown = 0;
		stuckStrikes = 0;
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 2.0f, 0.5f);
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.5f, 0.45f);
	}

	// ---- CHASE ----
	private void tickChase(ServerPlayer p) {
		faceEntity(p);
		if (hopCooldown > 0) hopCooldown--;

		// mendarat -> bunyi gedebuk
		if (this.onGround() && !wasOnGround) {
			this.playSound(SoundEvents.WOOL_FALL, 1.6f, 0.5f);
			this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.HOSTILE, 0.8f, 0.4f);
		}

		Vec3 to = p.position().subtract(this.position());
		double hd = Math.sqrt(to.x * to.x + to.z * to.z);

		// zona aman: pocong tidak bisa menangkap, berhenti di batas lalu hilang
		if (safeNow) {
			if (hd <= PocongConfig.SAFE_STOP_DIST) {
				freeze();
				if (++safeTicks > PocongConfig.SAFE_LINGER_TICKS) {
					vanish(true);
				}
				return;
			}
		} else {
			safeTicks = 0;
			if (this.getBoundingBox().inflate(0.5, 0.0, 0.5).intersects(p.getBoundingBox())) {
				scare(p, 0);
				return;
			}
		}

		if (this.onGround() && hopCooldown <= 0 && hd > 0.5) {
			double rubber = 1.0 + Math.min(0.25, Math.max(0.0, hd - 12.0) / 60.0);
			double hv = PocongConfig.HOP_SPEED * rubber;
			if (HauntSpots.isLookingAt(p, this, STARE_DOT)) hv *= PocongConfig.CHASE_STARE_SLOW;
			double vy = this.horizontalCollision ? PocongConfig.HOP_HEIGHT + 0.2 : PocongConfig.HOP_HEIGHT;
			this.setDeltaMovement(to.x / hd * hv, vy, to.z / hd * hv);
			this.hasImpulse = true;
			this.hopCooldown = PocongConfig.HOP_COOLDOWN_TICKS;
			this.playSound(SoundEvents.WOOL_HIT, 1.0f, 0.5f);
		}

		// macet -> teleport ke dekat pemain (di luar pandangan)
		if (++stuckCheck >= 20) {
			stuckCheck = 0;
			double moved = this.position().subtract(stuckPos).horizontalDistance();
			stuckPos = this.position();
			if (moved < 1.0 && hd > 3.0) stuckStrikes++; else stuckStrikes = 0;
			if (stuckStrikes >= 2) {
				stuckStrikes = 0;
				Vec3 s = HauntSpots.findPeekSpot((ServerLevel) this.level(), p, 6.0, 10.0, 180.0, false, this.random);
				if (s != null) blinkTo(s);
			}
		}

		if (stateTicks > PocongConfig.CHASE_MAX_TICKS || this.distanceTo(p) > 70.0) {
			vanish(true);
		}
	}

	// ---- AMBUSH ----
	private void tickAmbush(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (stateTicks == 5) {
			scare(p, 0);
		}
	}

	// ---- BEDSIDE ----
	private void tickBedside(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (!p.isSleeping() && stateTicks > 2) {
			// pemain keburu bangun: lanjut jadi pengintai biasa
			setPocongState(STATE_PEEK);
			stareTicks = 0;
			lookAwayTicks = 0;
			return;
		}
		ServerLevel level = (ServerLevel) this.level();
		if (stateTicks == 1) {
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.8f);
		} else if (stateTicks == 30) {
			Vec3 s = HauntSpots.findAroundBed(level, p, 3.4);
			if (s != null) blinkTo(s);
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.6f, 1.0f);
		} else if (stateTicks == 52) {
			Vec3 s = HauntSpots.findAroundBed(level, p, 2.0);
			if (s != null) blinkTo(s);
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 2.0f, 1.2f);
		} else if (stateTicks == 62) {
			scare(p, 1);
			p.stopSleepInBed(true, true);
		}
	}

	// ---- SCARED ----
	private void tickScared(ServerPlayer p) {
		freeze();
		faceEntity(p);
		if (stateTicks > 24) {
			vanish(true);
		}
	}

	// ---- CURSE (Kutukan Pocong) ----
	/**
	 * Pocong berdiri di depan pemain dan merayap mendekat. Kutukan punya 3 fase (Tanda, Gelap, Kafan) yang
	 * makin mencekam. Pemain selamat dengan SALAH SATU cara sebelum waktu habis, kalau tidak pemain mati:
	 *  1) Tatapan : berpaling dari pocong sambil jongkok.
	 *  2) Cahaya  : berdiri dekat cahaya terang (obor, lentera, lilin).
	 *  3) Warkop  : berada dekat NPC warkop.
	 *  4) Doa     : ketik doa di chat (bismillah, dst) sebanyak CURSE_DOA_NEEDED kali; tiap doa mendorong pocong mundur.
	 *  5) Kemenyan: berdiri dekat api unggun yang menyala.
	 * Menatap pocong mempercepat habisnya waktu. Pocong tidak bisa dipukul selama kutukan.
	 */
	private void startCurse(ServerPlayer p) {
		setPocongState(STATE_CURSE);
		curseTicks = 0;
		gazeBreak = 0;
		lightBreak = 0;
		warkopBreak = 0;
		fireBreak = 0;
		warkopNear = false;
		fireNear = false;
		doaCount = 0;
		doaCooldown = 0;
		lastPhase = -1;
		pendingDoa = null;
		ACTIVE_CURSES.put(p.getUUID(), this);
		Vec3 s = HauntSpots.findFrontSpot((ServerLevel) this.level(), p,
				new double[] {PocongConfig.CURSE_START_DIST, PocongConfig.CURSE_START_DIST - 0.5, PocongConfig.CURSE_START_DIST - 1.0});
		if (s != null) blinkTo(s);
		this.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.6f, 0.5f);
	}

	private int cursePhase() {
		int third = Math.max(1, PocongConfig.CURSE_TICKS / 3);
		return Math.min(2, curseTicks / third);
	}

	private static boolean campfireNear(ServerLevel level, BlockPos center) {
		int r = PocongConfig.CURSE_FIRE_RADIUS;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -1, -r), center.offset(r, 2, r))) {
			BlockState st = level.getBlockState(pos);
			if ((st.is(Blocks.CAMPFIRE) || st.is(Blocks.SOUL_CAMPFIRE)) && st.getValue(CampfireBlock.LIT)) {
				return true;
			}
		}
		return false;
	}

	private void tickCurse(ServerPlayer p) {
		freeze();
		faceEntity(p);
		ServerLevel level = (ServerLevel) this.level();
		if (p.isCreative() || p.isSpectator()) {
			endCurse(p);
			vanish(true);
			return;
		}

		boolean staring = HauntSpots.isLookingAt(p, this, STARE_DOT);
		boolean inView = HauntSpots.isLookingAt(p, this, VIEW_DOT);
		int phase = cursePhase();

		// ---- ritual doa ----
		if (doaCooldown > 0) doaCooldown--;
		String doa = pendingDoa;
		if (doa != null) {
			pendingDoa = null;
			if (doaCooldown <= 0) {
				doaCooldown = PocongConfig.CURSE_DOA_COOLDOWN;
				doaCount++;
				curseTicks = Math.max(0, curseTicks - PocongConfig.CURSE_DOA_REFUND);
				pushBack(p, PocongConfig.CURSE_DOA_PUSHBACK);
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.0, getZ(), 20, 0.3, 0.8, 0.3, 0.02);
				playToPlayer(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 0.7f);
				playToPlayer(p, SoundEvents.ENDERMAN_SCREAM, 0.8f, 0.4f);
				if (doaCount >= PocongConfig.CURSE_DOA_NEEDED) {
					endCurseSurvived(p);
					return;
				}
			}
		}

		// ---- pocong merayap, makin cepat di tiap fase ----
		double mult = phase == 0 ? 1.0 : (phase == 1 ? PocongConfig.CURSE_PHASE2_CREEP_MULT : PocongConfig.CURSE_PHASE3_CREEP_MULT);
		Vec3 to = p.position().subtract(this.position());
		double hd = Math.sqrt(to.x * to.x + to.z * to.z);
		if (hd > 1.6) {
			double k = PocongConfig.CURSE_CREEP_SPEED * mult / hd;
			blinkTo(new Vec3(getX() + to.x * k, getY(), getZ() + to.z * k));
		}

		// ---- waktu habis (lebih cepat kalau ditatap) ----
		curseTicks += staring ? PocongConfig.CURSE_STARE_DRAIN : 1;

		// ---- efek per fase ----
		if (phase != lastPhase) {
			lastPhase = phase;
			onPhaseStart(p, level, phase);
		}
		if (stateTicks % 40 == 0) {
			if (phase >= 1) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
			if (phase >= 2) {
				p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, false));
				p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0, false, false));
			}
		}
		if (stateTicks % 6 == 0 && phase >= 1) {
			level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.0, getZ(), 1, 0.3, 0.8, 0.3, 0.01);
		}
		// suara palsu di belakang pemain
		if (stateTicks % (phase == 0 ? 90 : (phase == 1 ? 55 : 30)) == 0) {
			double yaw = Math.toRadians(p.getYRot());
			double bx = p.getX() + Math.sin(yaw) * 3.0;
			double bz = p.getZ() - Math.cos(yaw) * 3.0;
			SoundEvent snd = phase == 0 ? SoundEvents.WOOL_STEP : (phase == 1 ? SoundEvents.AMBIENT_CAVE.value() : SoundEvents.GHAST_SCREAM);
			level.playSound(null, bx, p.getY(), bz, snd, SoundSource.HOSTILE, phase == 2 ? 0.5f : 1.0f, 0.5f);
		}

		// ---- syarat selamat ----
		if (stateTicks % 5 == 0) {
			AABB box = p.getBoundingBox().inflate(PocongConfig.CURSE_WARKOP_RADIUS);
			warkopNear = !level.getEntitiesOfClass(Entity.class, box,
					e -> "warkop".equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace())).isEmpty();
		}
		if (stateTicks % 10 == 0) {
			fireNear = campfireNear(level, p.blockPosition());
		}
		boolean away = !inView && p.isShiftKeyDown();
		boolean lit = level.getBrightness(LightLayer.BLOCK, p.blockPosition()) >= PocongConfig.CURSE_LIGHT_LEVEL;
		gazeBreak = away ? gazeBreak + 1 : Math.max(0, gazeBreak - 2);
		lightBreak = lit ? lightBreak + 1 : Math.max(0, lightBreak - 2);
		warkopBreak = warkopNear ? warkopBreak + 1 : Math.max(0, warkopBreak - 2);
		fireBreak = fireNear ? fireBreak + 1 : Math.max(0, fireBreak - 2);
		if (gazeBreak >= PocongConfig.CURSE_BREAK_TICKS
				|| lightBreak >= PocongConfig.CURSE_BREAK_TICKS
				|| warkopBreak >= PocongConfig.CURSE_BREAK_TICKS
				|| fireBreak >= PocongConfig.CURSE_BREAK_TICKS) {
			endCurseSurvived(p);
			return;
		}

		// ---- detak jantung + action bar ----
		int beat = Math.max(6, 40 - curseTicks / 14);
		if (stateTicks % beat == 0) {
			playToPlayer(p, SoundEvents.WARDEN_HEARTBEAT, 1.6f, 0.9f + curseTicks / 900.0f);
		}
		if (stateTicks % 10 == 0) {
			int left = Math.max(0, (PocongConfig.CURSE_TICKS - curseTicks) / 20);
			String color = phase == 0 ? "§e" : (phase == 1 ? "§6" : "§4");
			p.displayClientMessage(Component.literal(color + "Kutukan Pocong [" + PocongConfig.CURSE_PHASE_NAMES[phase]
					+ "] " + left + " detik  §7doa " + doaCount + "/" + PocongConfig.CURSE_DOA_NEEDED), true);
		}

		// ---- 5 detik terakhir: pocong menempel, tiap detik berdesir ----
		int ticksLeft = PocongConfig.CURSE_TICKS - curseTicks;
		if (ticksLeft <= 100 && stateTicks % 20 == 0) {
			playToPlayer(p, SoundEvents.WARDEN_NEARBY_CLOSE, 1.2f, 0.7f);
		}

		if (curseTicks >= PocongConfig.CURSE_TICKS) {
			p.sendSystemMessage(Component.literal("<Pocong> sudah kubilang... jangan noleh"));
			ServerPlayNetworking.send(p, new JumpscarePayload(0));
			endCurse(p);
			p.hurt(this.damageSources().genericKill(), Float.MAX_VALUE);
			vanish(true);
		}
	}

	private void onPhaseStart(ServerPlayer p, ServerLevel level, int phase) {
		String[] lines = PocongConfig.CURSE_WHISPERS[phase];
		for (String line : lines) {
			p.sendSystemMessage(Component.literal("<Pocong> " + line));
		}
		if (phase >= 1) {
			level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 0.8f, 0.5f);
		}
		if (phase == 2) {
			level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.5f, 0.4f);
		}
	}

	private void pushBack(ServerPlayer p, double dist) {
		Vec3 away = this.position().subtract(p.position());
		double hd = Math.sqrt(away.x * away.x + away.z * away.z);
		if (hd < 0.01) return;
		blinkTo(new Vec3(getX() + away.x / hd * dist, getY(), getZ() + away.z / hd * dist));
	}

	private void endCurse(ServerPlayer p) {
		ACTIVE_CURSES.remove(p.getUUID(), this);
	}

	private void endCurseSurvived(ServerPlayer p) {
		endCurse(p);
		HauntDirector.markSurvived(p.getUUID());
		p.sendSystemMessage(Component.literal("<Pocong> ...kali ini kamu selamat"));
		p.removeEffect(MobEffects.DARKNESS);
		p.removeEffect(MobEffects.CONFUSION);
		p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
		this.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0f, 0.4f);
		vanish(true);
	}

	// ------------------------------------------------------------------ jumpscare

	private void scare(ServerPlayer p, int variant) {
		boolean wasChasing = getPocongState() == STATE_CHASE;
		setPocongState(STATE_SCARED);
		ServerPlayNetworking.send(p, new JumpscarePayload(variant));
		p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
		p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, false));
		if (wasChasing && p.getHealth() > 6.0f) {
			p.hurt(this.damageSources().mobAttack(this), PocongConfig.CATCH_DAMAGE);
		}
		if (wasChasing && this.random.nextDouble() < PocongConfig.CURSE_CHANCE_ON_CATCH) {
			startCurse(p);
		}
	}

	// ------------------------------------------------------------------ util

	private void blinkTo(Vec3 s) {
		this.moveTo(s.x, s.y, s.z, this.getYRot(), 0.0f);
		this.setDeltaMovement(Vec3.ZERO);
		this.fallDistance = 0.0f;
	}

	private void freeze() {
		if (this.onGround()) {
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		}
	}

	private void faceEntity(Entity e) {
		Vec3 to = e.getEyePosition().subtract(this.getEyePosition());
		float yaw = (float) (Mth.atan2(to.z, to.x) * (180.0 / Math.PI)) - 90.0f;
		float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;
	}

	private void playToPlayer(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
		this.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
	}

	public void vanish(boolean withEffects) {
		if (this.level() instanceof ServerLevel sl) {
			if (withEffects) {
				sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.2, getZ(), 18, 0.3, 0.9, 0.3, 0.02);
				sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.7f, 0.5f);
			}
		}
		this.discard();
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		int st = getPocongState();
		if (st == STATE_CURSE && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (st != STATE_CHASE && st != STATE_SCARED && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// diserang saat ngintip/menyergap: hantunya melenyap
			if (!this.level().isClientSide && source.getEntity() instanceof Player) {
				vanish(true);
			}
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		ACTIVE_CURSES.values().removeIf(e -> e == this);
		super.remove(reason);
	}

	@Override
	protected boolean shouldDespawnInPeaceful() {
		return false;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		if (getPocongState() != STATE_CHASE) return;
		this.playSound(SoundEvents.WOOL_STEP, 0.7f, 0.6f);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VEX_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.GHAST_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}
}
