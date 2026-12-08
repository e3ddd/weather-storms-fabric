package dev.e3ddd.gustline.storm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Shared shelter exposure: 0 = fully sheltered, 1 = fully exposed.
 * Cached ~10 ticks and on significant movement / wind change.
 */
public final class WindExposure {
	private static final int CACHE_TICKS = 10;
	private static final int MOVE_THRESHOLD = 2;
	private static final int ROOF_CHECK = 8;
	private static final int WIND_RAY = 6;

	private static UUID cacheId;
	private static BlockPos cachePos;
	private static long cacheTick = Long.MIN_VALUE;
	private static float cacheWindX;
	private static float cacheWindZ;
	private static float cacheValue = 1.0f;

	private WindExposure() {
	}

	public static float exposure(Level level, Entity entity) {
		return exposure(level, entity, 0.0f, 0.0f);
	}

	public static float exposure(Level level, Entity entity, float windX, float windZ) {
		BlockPos feet = entity.blockPosition();
		if (!level.hasChunkAt(feet)) {
			return 0.0f;
		}
		long time = level.getGameTime();
		UUID id = entity.getUUID();
		if (cacheId != null
				&& cacheId.equals(id)
				&& time - cacheTick < CACHE_TICKS
				&& cachePos != null
				&& cachePos.distManhattan(feet) < MOVE_THRESHOLD
				&& Math.abs(cacheWindX - windX) < 0.02f
				&& Math.abs(cacheWindZ - windZ) < 0.02f) {
			return cacheValue;
		}
		float value = compute(level, feet, windX, windZ);
		cacheId = id;
		cachePos = feet.immutable();
		cacheTick = time;
		cacheWindX = windX;
		cacheWindZ = windZ;
		cacheValue = value;
		return value;
	}

	private static float compute(Level level, BlockPos feet, float windX, float windZ) {
		float roof = roofShelter(level, feet);
		float walls = wallShelter(level, feet);
		float windward = windwardShelter(level, feet, windX, windZ);
		float underground = verticalEnclosure(level, feet);

		// Roof alone must not fully protect (caps roof contribution).
		float shelter = roof * 0.32f + walls * 0.38f + windward * 0.30f;
		shelter = Math.max(shelter, underground * 0.92f);
		shelter = Mth.clamp(shelter, 0.0f, 1.0f);
		return Mth.clamp(1.0f - shelter, 0.0f, 1.0f);
	}

	/** Solid collision above head. Partial if sparse / high. */
	private static float roofShelter(Level level, BlockPos feet) {
		int solid = 0;
		int firstSolid = -1;
		for (int dy = 2; dy <= ROOF_CHECK; dy++) {
			BlockPos above = feet.above(dy);
			if (!level.hasChunkAt(above)) {
				break;
			}
			if (blocksWind(level, above)) {
				solid++;
				if (firstSolid < 0) {
					firstSolid = dy;
				}
			}
		}
		if (solid == 0) {
			return 0.0f;
		}
		float closeness = firstSolid <= 3 ? 1.0f : firstSolid <= 5 ? 0.7f : 0.4f;
		return Mth.clamp((solid / 3.0f) * closeness, 0.0f, 1.0f);
	}

	/** Surrounding solid walls / glass at body height. Open doors reduce this. */
	private static float wallShelter(Level level, BlockPos feet) {
		float score = 0.0f;
		BlockPos[] heights = {feet, feet.above()};
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			float side = 0.0f;
			for (BlockPos height : heights) {
				BlockPos sidePos = height.relative(dir);
				if (blocksWind(level, sidePos)) {
					side += 0.5f;
				} else {
					// Partial: adjacent solid one step further (narrow opening / doorway depth).
					BlockPos deeper = sidePos.relative(dir);
					if (blocksWind(level, deeper)) {
						side += 0.2f;
					}
				}
			}
			score += Mth.clamp(side, 0.0f, 1.0f);
		}
		return score / 4.0f;
	}

	/** Obstruction along current wind direction. */
	private static float windwardShelter(Level level, BlockPos feet, float windX, float windZ) {
		float len = Mth.sqrt(windX * windX + windZ * windZ);
		Direction dir;
		if (len < 1.0e-4f) {
			dir = Direction.NORTH;
		} else {
			dir = Direction.getNearest(windX / len, 0.0f, windZ / len);
		}
		int hits = 0;
		BlockPos eye = feet.above();
		for (int step = 1; step <= WIND_RAY; step++) {
			BlockPos pos = eye.relative(dir, step);
			if (!level.hasChunkAt(pos)) {
				break;
			}
			if (blocksWind(level, pos)) {
				hits++;
				if (step <= 2) {
					hits++;
				}
			}
		}
		return Mth.clamp(hits / 5.0f, 0.0f, 1.0f);
	}

	/** Deep solid cover (caves / buried). Not sky-only. */
	private static float verticalEnclosure(Level level, BlockPos feet) {
		int solid = 0;
		for (int dy = 1; dy <= 12; dy++) {
			BlockPos above = feet.above(dy);
			if (!level.hasChunkAt(above)) {
				break;
			}
			if (blocksWind(level, above)) {
				solid++;
			}
		}
		if (solid >= 8) {
			return 1.0f;
		}
		if (solid >= 5) {
			return 0.75f;
		}
		if (solid >= 3) {
			return 0.35f;
		}
		return 0.0f;
	}

	/** Glass and other solid collision shapes block wind; non-full doors/openings do not. */
	private static boolean blocksWind(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			return false;
		}
		return state.isCollisionShapeFullBlock(level, pos);
	}

	public static Vec3 windPush(float windX, float windZ, int strength, float gust, float exposure) {
		if (exposure < 0.05f) {
			return Vec3.ZERO;
		}
		float len = (float) Math.sqrt(windX * windX + windZ * windZ);
		float nx = len > 1.0e-4f ? windX / len : 0.0f;
		float nz = len > 1.0e-4f ? windZ / len : 0.0f;
		float force = (0.004f + strength * 0.0022f) * (0.65f + gust * 0.7f) * exposure;
		return new Vec3(nx * force, 0.0, nz * force);
	}

	/** Scale horizontal velocity when moving against wind. Max ~60% slowdown at strength 10. */
	public static Vec3 applyHeadwind(Vec3 motion, float windX, float windZ, int strength, float exposure) {
		double speed = motion.horizontalDistance();
		if (speed < 1.0e-4 || exposure < 0.05f || strength <= 0) {
			return motion;
		}
		float len = (float) Math.sqrt(windX * windX + windZ * windZ);
		if (len < 1.0e-4f) {
			return motion;
		}
		double mx = motion.x / speed;
		double mz = motion.z / speed;
		double wx = windX / len;
		double wz = windZ / len;
		double against = -(mx * wx + mz * wz);
		if (against <= 0.0) {
			return motion;
		}
		double maxSlow = 0.60 * (strength / 10.0) * exposure;
		double scale = 1.0 - against * maxSlow * 0.35;
		return new Vec3(motion.x * scale, motion.y, motion.z * scale);
	}
}
