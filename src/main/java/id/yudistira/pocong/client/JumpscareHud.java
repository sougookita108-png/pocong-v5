package id.yudistira.pocong.client;

import com.mojang.blaze3d.systems.RenderSystem;
import id.yudistira.pocong.PocongMod;
import java.util.Random;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Jumpscare layar penuh yang mengganggu:
 * 3 wajah berbeda berkedip cepat, guncangan, glitch (potongan geser), pemisahan warna merah/cyan,
 * static, scanline, kilat putih/merah, suara berlapis, lalu "bayangan" wajah yang muncul sekilas sesudahnya.
 */
public final class JumpscareHud {
	private static final ResourceLocation[] FACES = {
			PocongMod.id("textures/gui/jumpscare_1.png"),
			PocongMod.id("textures/gui/jumpscare_2.png"),
			PocongMod.id("textures/gui/jumpscare_3.png"),
	};
	private static final int TEX = 1024;
	private static final int DURATION = 76;
	private static final int AFTERGLOW = 90;
	private static final Random RNG = new Random();

	private static int ticksLeft = 0;
	private static int afterglow = 0;
	private static int variant = 0;
	private static int frame = 0;
	private static int frameHold = 0;
	private static int flashTicks = 0;

	private JumpscareHud() {}

	public static void trigger(int v) {
		ticksLeft = DURATION;
		afterglow = 0;
		variant = v;
		frame = v == 1 ? 1 : 0;
		frameHold = 0;
		flashTicks = 0;
		playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 1.0f);
		playSound(SoundEvents.ENDERMAN_SCREAM, 0.5f, 1.0f);
		playSound(SoundEvents.GHAST_SCREAM, 0.6f, 1.0f);
	}

	private static void playSound(SoundEvent sound, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
	}

	public static void tick() {
		if (ticksLeft > 0) {
			ticksLeft--;
			int elapsed = DURATION - ticksLeft;

			// efek suara berlapis
			if (elapsed == 3) playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 0.5f, 1.0f);
			if (elapsed == 14) playSound(SoundEvents.ENDERMAN_SCREAM, 0.4f, 0.9f);
			if (elapsed == 30) playSound(SoundEvents.WARDEN_ROAR, 0.7f, 0.9f);

			// wajah berkedip acak di 40 tick pertama, lalu tertahan pada wajah menjerit
			if (elapsed < 40) {
				if (--frameHold <= 0) {
					int next;
					do {
						next = RNG.nextInt(FACES.length);
					} while (next == frame);
					frame = next;
					frameHold = 1 + RNG.nextInt(3);
				}
			} else {
				frame = 1;
			}
			if (flashTicks > 0) flashTicks--;
			if (RNG.nextInt(9) == 0) flashTicks = 2;

			if (ticksLeft == 0) {
				afterglow = AFTERGLOW;
				playSound(SoundEvents.WARDEN_HEARTBEAT, 0.9f, 1.4f);
			}
		} else if (afterglow > 0) {
			afterglow--;
			if (afterglow == 60) playSound(SoundEvents.WARDEN_HEARTBEAT, 0.9f, 1.4f);
			if (afterglow == 30) playSound(SoundEvents.WARDEN_HEARTBEAT, 1.0f, 1.6f);
		}
	}

	public static void render(GuiGraphics g, DeltaTracker deltaTracker) {
		if (ticksLeft <= 0 && afterglow <= 0) {
			return;
		}
		int w = g.guiWidth();
		int h = g.guiHeight();
		RenderSystem.enableBlend();

		if (ticksLeft > 0) {
			float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
			float elapsed = (DURATION - ticksLeft) + partial;
			float p = Math.min(1.0f, elapsed / DURATION);
			float alpha = p < 0.82f ? 1.0f : Math.max(0.0f, 1.0f - (p - 0.82f) / 0.18f);

			g.fill(0, 0, w, h, ((int) (alpha * 255) << 24));

			// ukuran membesar (overscan) + guncangan keras yang mereda + denyut
			float pulse = 1.0f + 0.05f * (float) Math.sin(elapsed * 1.7f);
			int size = (int) (h * (1.12f + 0.45f * p) * pulse);
			float shakeAmt = h * 0.035f * (1.0f - p * 0.85f);
			int sx = (int) ((RNG.nextFloat() - 0.5f) * 2 * shakeAmt);
			int sy = (int) ((RNG.nextFloat() - 0.5f) * 2 * shakeAmt);
			int x = (w - size) / 2 + sx;
			int y = (h - size) / 2 + sy;

			ResourceLocation tex = FACES[frame];
			int split = Math.max(2, (int) (size * (0.012f + 0.012f * (1.0f - p))));

			// pemisahan warna: merah ke kiri, cyan ke kanan
			g.setColor(1.0f, 0.1f, 0.1f, 0.6f * alpha);
			g.blit(tex, x - split, y, size, size, 0.0f, 0.0f, TEX, TEX, TEX, TEX);
			g.setColor(0.1f, 0.9f, 1.0f, 0.6f * alpha);
			g.blit(tex, x + split, y, size, size, 0.0f, 0.0f, TEX, TEX, TEX, TEX);
			g.setColor(1.0f, 1.0f, 1.0f, alpha);
			g.blit(tex, x, y, size, size, 0.0f, 0.0f, TEX, TEX, TEX, TEX);

			// glitch: potongan horizontal bergeser
			if (flashTicks > 0 || RNG.nextInt(4) == 0) {
				int slices = 2 + RNG.nextInt(3);
				for (int i = 0; i < slices; i++) {
					int sliceTexH = 40 + RNG.nextInt(140);
					int sliceTexY = RNG.nextInt(TEX - sliceTexH);
					int dstH = Math.max(1, sliceTexH * size / TEX);
					int dstY = y + sliceTexY * size / TEX;
					int off = (int) ((RNG.nextFloat() - 0.5f) * size * 0.18f);
					g.blit(tex, x + off, dstY, size, dstH, 0.0f, (float) sliceTexY, TEX, sliceTexH, TEX, TEX);
				}
			}
			g.setColor(1.0f, 1.0f, 1.0f, 1.0f);

			drawNoise(g, w, h, 1.0f - p * 0.6f);
			drawScanlines(g, w, h);

			// vinyet atas & bawah
			g.fillGradient(0, 0, w, h / 4, 0xCC000000, 0x00000000);
			g.fillGradient(0, h - h / 4, w, h, 0x00000000, 0xCC000000);

			// kilat putih di awal, lalu merah
			if (elapsed < 3.0f) {
				int a = (int) ((1.0f - elapsed / 3.0f) * 235);
				g.fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
			} else if (elapsed < 10.0f) {
				int a = (int) ((1.0f - (elapsed - 3.0f) / 7.0f) * 130);
				g.fill(0, 0, w, h, (a << 24) | 0xAA0000);
			}
			if (flashTicks > 0 && p < 0.7f) {
				g.fill(0, 0, w, h, (60 << 24) | 0xFF2020);
			}
		} else {
			// bayangan sesudah jumpscare: wajah muncul sekilas 3 kali
			boolean flash = (afterglow >= 84 && afterglow <= 86) || (afterglow >= 55 && afterglow <= 56)
					|| (afterglow >= 22 && afterglow <= 24);
			float fade = afterglow / (float) AFTERGLOW;
			if (flash) {
				int size = (int) (h * 1.15f);
				g.setColor(1.0f, 1.0f, 1.0f, 0.35f + 0.25f * fade);
				g.blit(FACES[afterglow % FACES.length], (w - size) / 2, (h - size) / 2, size, size,
						0.0f, 0.0f, TEX, TEX, TEX, TEX);
				g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
				drawNoise(g, w, h, 0.8f);
			} else if (RNG.nextInt(6) == 0) {
				drawNoise(g, w, h, 0.25f * fade);
			}
		}
		RenderSystem.disableBlend();
	}

	/** Static TV: kotak-kotak abu acak + garis robek horizontal. */
	private static void drawNoise(GuiGraphics g, int w, int h, float intensity) {
		int n = (int) (110 * intensity);
		for (int i = 0; i < n; i++) {
			int rw = 2 + RNG.nextInt(Math.max(3, w / 40));
			int rh = 1 + RNG.nextInt(4);
			int rx = RNG.nextInt(w);
			int ry = RNG.nextInt(h);
			int gray = 90 + RNG.nextInt(166);
			int a = (int) ((25 + RNG.nextInt(95)) * intensity);
			g.fill(rx, ry, Math.min(w, rx + rw), Math.min(h, ry + rh), (a << 24) | (gray << 16) | (gray << 8) | gray);
		}
		if (RNG.nextInt(3) == 0) {
			int ty = RNG.nextInt(h);
			int th = 2 + RNG.nextInt(Math.max(3, h / 30));
			g.fill(0, ty, w, Math.min(h, ty + th), ((int) (70 * intensity) << 24) | 0xCCCCCC);
		}
	}

	private static void drawScanlines(GuiGraphics g, int w, int h) {
		int step = Math.max(3, h / 160);
		for (int yy = 0; yy < h; yy += step) {
			g.fill(0, yy, w, yy + 1, 0x38000000);
		}
	}
}
