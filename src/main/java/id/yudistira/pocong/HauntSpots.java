package id.yudistira.pocong;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Pencari posisi untuk pocong + pengecek apakah pemain sedang menatapnya. */
public final class HauntSpots {
	private HauntSpots() {}

	private static final int[] Y_ORDER = {0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5};

	/** Apakah pemain menatap entitas itu (arah pandang + garis pandang bebas). */
	public static boolean isLookingAt(Player p, Entity e, double minDot) {
		Vec3 look = p.getViewVector(1.0f);
		Vec3 to = e.getEyePosition().subtract(p.getEyePosition()).normalize();
		return look.dot(to) > minDot && p.hasLineOfSight(e);
	}

	public static boolean clearLine(ServerLevel level, Vec3 from, Vec3 to, Entity ctx) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx))
				.getType() == HitResult.Type.MISS;
	}

	/** Cari tempat berdiri (tanah padat + ruang 2.4 blok) di kolom x,z dekat ketinggian nearY. */
	public static Vec3 findStand(ServerLevel level, double x, double z, double nearY) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int baseY = Mth.floor(nearY);
		for (int dy : Y_ORDER) {
			int y = baseY + dy;
			pos.set(Mth.floor(x), y, Mth.floor(z));
			if (!level.hasChunkAt(pos)) return null;
			BlockPos below = pos.below();
			BlockState bs = level.getBlockState(below);
			if (!bs.isFaceSturdy(level, below, Direction.UP)) continue;
			AABB box = new AABB(x - 0.4, y, z - 0.4, x + 0.4, y + 2.4, z + 0.4);
			if (!level.noCollision(box)) continue;
			if (level.containsAnyLiquid(box)) continue;
			return new Vec3(x, y, z);
		}
		return null;
	}

	/** Berapa sisi badan pocong yang menempel blok padat (kesan "ngintip dari balik sesuatu"). */
	private static int coverScore(ServerLevel level, Vec3 s) {
		int score = 0;
		int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] o : d) {
			BlockPos bp = BlockPos.containing(s.x + o[0], s.y + 1.0, s.z + o[1]);
			if (!level.getBlockState(bp).getCollisionShape(level, bp).isEmpty()) score++;
		}
		return score;
	}

	/**
	 * Posisi mengintip dari kejauhan: terlihat dari mata pemain, di sekitar arah pandangnya.
	 * Diutamakan yang menempel pohon/dinding.
	 */
	public static Vec3 findPeekSpot(ServerLevel level, Player p, double minD, double maxD,
									double maxAngleDeg, boolean needLos, RandomSource rnd) {
		Vec3 eye = p.getEyePosition();
		float yaw = p.getYRot();
		Vec3 best = null;
		int bestScore = -1;
		for (int i = 0; i < 48; i++) {
			double ang = Math.toRadians(yaw + (rnd.nextDouble() * 2 - 1) * maxAngleDeg);
			double d = minD + rnd.nextDouble() * (maxD - minD);
			double x = p.getX() - Math.sin(ang) * d;
			double z = p.getZ() + Math.cos(ang) * d;
			Vec3 s = findStand(level, x, z, p.getY());
			if (s == null || Math.abs(s.y - p.getY()) > 6) continue;
			if (needLos && !clearLine(level, eye, s.add(0, 2.0, 0), p)) continue;
			int score = coverScore(level, s);
			if (score >= 4) continue;
			score = score * 2 + rnd.nextInt(2);
			if (score > bestScore) {
				bestScore = score;
				best = s;
			}
		}
		return best;
	}

	/** Tepat di depan mata pemain (arah horizontal pandangan). */
	public static Vec3 findFrontSpot(ServerLevel level, Player p, double[] dists) {
		double yaw = Math.toRadians(p.getYRot());
		Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 eye = p.getEyePosition();
		for (double d : dists) {
			Vec3 s = findStand(level, p.getX() + fwd.x * d, p.getZ() + fwd.z * d, p.getY());
			if (s != null && Math.abs(s.y - p.getY()) <= 1.5 && clearLine(level, eye, s.add(0, 1.6, 0), p)) {
				return s;
			}
		}
		return null;
	}

	/** Arah pandang pemain yang sedang tidur (menghadap kaki ranjang). */
	public static Vec3 sleeperViewDir(ServerLevel level, Player p) {
		Optional<BlockPos> sp = p.getSleepingPos();
		if (sp.isPresent()) {
			BlockState st = level.getBlockState(sp.get());
			if (st.getBlock() instanceof BedBlock) {
				Direction foot = st.getValue(BedBlock.FACING).getOpposite();
				return new Vec3(foot.getStepX(), 0, foot.getStepZ());
			}
		}
		double yaw = Math.toRadians(p.getYRot());
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}

	/** Posisi di sekitar ranjang, diutamakan searah pandang si penidur. */
	public static Vec3 findAroundBed(ServerLevel level, Player p, double dist) {
		Vec3 view = sleeperViewDir(level, p);
		double base = Math.atan2(-view.x, view.z); // yaw (radian) searah pandang
		double[] offsets = {0, 20, -20, 40, -40, 65, -65, 90, -90, 130, -130, 180};
		for (double off : offsets) {
			double a = base + Math.toRadians(off);
			Vec3 s = findStand(level, p.getX() - Math.sin(a) * dist, p.getZ() + Math.cos(a) * dist, p.getY());
			if (s != null && Math.abs(s.y - p.getY()) <= 1.5) return s;
		}
		return null;
	}

	/** Posisi di belakang pemain (untuk suara langkah). */
	public static Vec3 behind(Player p, double dist) {
		double yaw = Math.toRadians(p.getYRot());
		return new Vec3(p.getX() + Math.sin(yaw) * dist, p.getY(), p.getZ() - Math.cos(yaw) * dist);
	}
}
