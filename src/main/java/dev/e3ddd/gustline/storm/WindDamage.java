package dev.e3ddd.gustline.storm;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.entity.FallingTreeEntity;
import dev.e3ddd.gustline.registry.GustlineBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class WindDamage {
	private static final int MAX_LOGS = 28;
	private static final int MAX_LEAVES = 64;

	private static int budget;
	private static int treeCooldown;
	private static final Map<Long, Long> evalCooldown = new HashMap<>();

	private static int dbgEval;
	private static int dbgVulnerable;
	private static int dbgResist;
	private static int dbgReinforce;
	private static int dbgExpose;
	private static int dbgDestroyed;

	private WindDamage() {
	}

	public static void tick(ServerLevel level, StormField field) {
		if (!GustlineConfig.windPhysicsEnabled) {
			return;
		}
		int strength = field.windStrength();
		if (strength < 6) {
			return;
		}
		if (treeCooldown > 0) {
			treeCooldown--;
		}
		budget = GustlineConfig.windMaxBlocksPerTick;
		long time = level.getGameTime();
		if (time % 5 != 0) {
			return;
		}
		pruneCooldowns(time);
		RandomSource random = level.getRandom();
		float wx = field.windX();
		float wz = field.windZ();
		float len = Mth.sqrt(wx * wx + wz * wz);
		float nx = len > 1.0e-4f ? wx / len : 1.0f;
		float nz = len > 1.0e-4f ? wz / len : 0.0f;
		Direction windDir = Direction.getNearest(nx, 0.0f, nz);
		if (windDir.getAxis() == Direction.Axis.Y) {
			windDir = Direction.EAST;
		}

		for (ServerPlayer player : level.players()) {
			if (budget <= 0) {
				break;
			}
			BlockPos origin = player.blockPosition();
			int radius = 12 + strength;
			if (strength >= 6 && time % 10 == 0) {
				damageVegetation(level, origin, radius, strength, random);
			}
			if (GustlineConfig.treeDamageEnabled && strength >= 7 && treeCooldown <= 0 && random.nextFloat() < treeChance(strength)) {
				if (tryFellTree(level, origin, radius, strength, nx, nz, random)) {
					treeCooldown = 18 + random.nextInt(28);
				}
			}
			if (GustlineConfig.structuralDamageEnabled
					&& strength >= GustlineConfig.structuralMinStrengthLoose
					&& time % GustlineConfig.structuralDamageIntervalTicks == 0) {
				damageStructures(level, field, origin, radius, strength, nx, nz, windDir, random, time);
			}
		}

		if (GustlineConfig.structuralDebugLog && time % 100 == 0 && (dbgEval > 0 || dbgDestroyed > 0)) {
			Gustline.LOGGER.info(
					"[Gustline] WindStruct eval={} vuln={} resist={} reinforce={} expose={} destroyed={}",
					dbgEval, dbgVulnerable, dbgResist, dbgReinforce, dbgExpose, dbgDestroyed
			);
			dbgEval = dbgVulnerable = dbgResist = dbgReinforce = dbgExpose = dbgDestroyed = 0;
		}
	}

	private static float treeChance(int strength) {
		return switch (strength) {
			case 7 -> 0.18f;
			case 8 -> 0.30f;
			case 9 -> 0.42f;
			default -> strength >= 10 ? 0.58f : 0.0f;
		};
	}

	private static void damageVegetation(ServerLevel level, BlockPos origin, int radius, int strength, RandomSource random) {
		int attempts = 8 + strength * 2;
		for (int i = 0; i < attempts && budget > 0; i++) {
			int x = origin.getX() + random.nextInt(radius * 2 + 1) - radius;
			int z = origin.getZ() + random.nextInt(radius * 2 + 1) - radius;
			if (!level.hasChunkAt(new BlockPos(x, origin.getY(), z))) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
			BlockPos pos = new BlockPos(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (state.is(GustlineBlockTags.WIND_LEAVES) || state.is(BlockTags.LEAVES) || state.is(BlockTags.REPLACEABLE)) {
				if (random.nextFloat() < 0.45f + strength * 0.05f) {
					level.destroyBlock(pos, true);
					budget--;
				}
			}
		}
	}

	private static void damageStructures(
			ServerLevel level,
			StormField field,
			BlockPos origin,
			int radius,
			int strength,
			float nx,
			float nz,
			Direction windDir,
			RandomSource random,
			long time
	) {
		int attempts = GustlineConfig.structuralSampleAttempts + strength * 2;
		int debrisBudget = GustlineConfig.structuralMaxDebris - countWindDebris(level, origin);
		if (debrisBudget <= 0) {
			return;
		}

		for (int i = 0; i < attempts && budget > 0 && debrisBudget > 0; i++) {
			// Sample vertical walls around the player — not heightmap surface only.
			int x = origin.getX() + random.nextInt(radius * 2 + 1) - radius;
			int z = origin.getZ() + random.nextInt(radius * 2 + 1) - radius;
			if (!level.hasChunkAt(new BlockPos(x, origin.getY(), z))) {
				continue;
			}
			if (!inActiveStormArea(field, x, z)) {
				continue;
			}

			int y;
			if ((i & 1) == 0) {
				// Player-relative vertical band (walls, houses, caves openings).
				y = origin.getY() + random.nextInt(12) - 2;
			} else {
				int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				y = surface - 1 - random.nextInt(Math.min(6, 2 + strength / 2));
			}
			if (y < level.getMinBuildHeight() + 1 || y > level.getMaxBuildHeight() - 1) {
				continue;
			}

			BlockPos pos = new BlockPos(x, y, z);
			if (!tryDestroyBlock(level, pos, strength, nx, nz, windDir, random, time)) {
				continue;
			}
			budget--;
			debrisBudget--;
		}
	}

	private static boolean tryDestroyBlock(
			ServerLevel level,
			BlockPos pos,
			int strength,
			float nx,
			float nz,
			Direction windDir,
			RandomSource random,
			long time
	) {
		long key = pos.asLong();
		Long last = evalCooldown.get(key);
		if (last != null && time - last < GustlineConfig.structuralEvalCooldownTicks) {
			return false;
		}
		evalCooldown.put(key, time);
		dbgEval++;

		if (level.getBlockEntity(pos) != null) {
			dbgResist++;
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			return false;
		}
		if (!isDestructible(level, pos, state, strength)) {
			dbgResist++;
			return false;
		}
		dbgVulnerable++;
		if (!isWindExposed(level, pos, windDir)) {
			dbgExpose++;
			return false;
		}
		if (wallThickness(level, pos, windDir) >= 2) {
			dbgReinforce++;
			return false;
		}
		float chance = destroyChance(state, strength);
		if (chance <= 0.0f || random.nextFloat() > chance) {
			return false;
		}
		if (launchDebris(level, pos, state, nx, nz, random)) {
			dbgDestroyed++;
			return true;
		}
		return false;
	}

	private static boolean inActiveStormArea(StormField field, int x, int z) {
		if (field.windStrength() < GustlineConfig.structuralMinStrengthLoose) {
			return false;
		}
		if (field.cells().isEmpty()) {
			return true;
		}
		for (StormCell cell : field.cells()) {
			double dx = x - cell.x;
			double dz = z - cell.z;
			double reach = cell.radius + 32.0;
			if (dx * dx + dz * dz <= reach * reach) {
				return true;
			}
		}
		// High wind near players still damages even outside cell edge.
		return field.windStrength() >= 8;
	}

	private static boolean isDestructible(ServerLevel level, BlockPos pos, BlockState state, int strength) {
		if (state.isAir() || !state.getFluidState().isEmpty()) {
			return false;
		}
		if (state.is(GustlineBlockTags.WIND_IMMUNE)) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0f) {
			return false;
		}
		if (state.is(GustlineBlockTags.WIND_LOOSE) && strength >= GustlineConfig.structuralMinStrengthLoose) {
			return true;
		}
		if (state.is(GustlineBlockTags.WIND_WEAK) && strength >= GustlineConfig.structuralMinStrengthWeak) {
			return true;
		}
		if (state.is(GustlineBlockTags.WIND_PLANKS) && strength >= GustlineConfig.structuralMinStrengthPlanks) {
			return true;
		}
		return false;
	}

	private static float destroyChance(BlockState state, int strength) {
		float scale = 0.65f + strength * 0.045f;
		if (state.is(GustlineBlockTags.WIND_LOOSE)) {
			return Mth.clamp(GustlineConfig.structuralLooseChance * scale, 0.0f, 0.95f);
		}
		if (state.is(GustlineBlockTags.WIND_WEAK)) {
			return Mth.clamp(GustlineConfig.structuralWeakChance * scale, 0.0f, 0.9f);
		}
		if (state.is(GustlineBlockTags.WIND_PLANKS)) {
			return Mth.clamp(GustlineConfig.structuralPlankChance * (0.7f + strength * 0.04f), 0.0f, 0.55f);
		}
		return 0.0f;
	}

	private static boolean isWindExposed(ServerLevel level, BlockPos pos, Direction windDir) {
		BlockPos windward = pos.relative(windDir.getOpposite());
		return !isReinforcingSolid(level, windward);
	}

	private static int wallThickness(ServerLevel level, BlockPos pos, Direction windDir) {
		int thickness = 0;
		BlockPos cursor = pos;
		for (int i = 0; i < 3; i++) {
			if (!level.hasChunkAt(cursor) || !isReinforcingSolid(level, cursor)) {
				break;
			}
			thickness++;
			cursor = cursor.relative(windDir);
		}
		return thickness;
	}

	private static boolean isReinforcingSolid(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty()) {
			return false;
		}
		if (state.is(BlockTags.LEAVES)
				|| state.is(BlockTags.REPLACEABLE)
				|| state.is(BlockTags.FLOWERS)
				|| state.is(BlockTags.SAPLINGS)
				|| state.is(BlockTags.CROPS)
				|| state.is(GustlineBlockTags.WIND_LEAVES)) {
			return false;
		}
		return state.isCollisionShapeFullBlock(level, pos);
	}

	private static boolean launchDebris(ServerLevel level, BlockPos pos, BlockState state, float nx, float nz, RandomSource random) {
		FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
		falling.setNoGravity(false);
		falling.noPhysics = false;
		falling.dropItem = true;
		falling.time = 1;
		falling.hurtMarked = true;
		falling.hasImpulse = true;
		double speed = 0.45 + random.nextDouble() * 0.55;
		double lift = 0.18 + random.nextDouble() * 0.28;
		falling.setDeltaMovement(nx * speed, lift, nz * speed);
		return true;
	}

	private static int countWindDebris(ServerLevel level, BlockPos origin) {
		AABB box = new AABB(origin).inflate(48.0);
		return level.getEntitiesOfClass(FallingBlockEntity.class, box, FallingBlockEntity::isAlive).size();
	}

	private static void pruneCooldowns(long time) {
		if (evalCooldown.size() < 256 || time % 100 != 0) {
			return;
		}
		int ttl = GustlineConfig.structuralEvalCooldownTicks * 4;
		Iterator<Map.Entry<Long, Long>> it = evalCooldown.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Long, Long> entry = it.next();
			if (time - entry.getValue() > ttl) {
				it.remove();
			}
		}
	}

	private static boolean tryFellTree(ServerLevel level, BlockPos origin, int radius, int strength, float nx, float nz, RandomSource random) {
		int maxLogs = strength >= 8 ? MAX_LOGS : 16;
		for (int attempt = 0; attempt < 8; attempt++) {
			int x = origin.getX() + random.nextInt(radius * 2 + 1) - radius;
			int z = origin.getZ() + random.nextInt(radius * 2 + 1) - radius;
			if (!level.hasChunkAt(new BlockPos(x, origin.getY(), z))) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
			BlockPos tip = new BlockPos(x, y, z);
			BlockPos logPos = findNearbyLog(level, tip, 3);
			if (logPos == null) {
				continue;
			}
			List<BlockPos> logs = collectLogs(level, logPos, maxLogs);
			if (logs.isEmpty() || logs.size() > maxLogs) {
				continue;
			}
			if (!looksNatural(level, logs)) {
				continue;
			}
			return fell(level, logs, nx, nz);
		}
		return false;
	}

	private static BlockPos findNearbyLog(ServerLevel level, BlockPos tip, int range) {
		for (BlockPos pos : BlockPos.betweenClosed(tip.offset(-range, -4, -range), tip.offset(range, 1, range))) {
			if (level.getBlockState(pos).is(BlockTags.LOGS)) {
				return pos.immutable();
			}
		}
		return null;
	}

	private static List<BlockPos> collectLogs(ServerLevel level, BlockPos start, int max) {
		List<BlockPos> out = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start);
		seen.add(start);
		while (!queue.isEmpty() && out.size() < max) {
			BlockPos pos = queue.removeFirst();
			if (!level.getBlockState(pos).is(BlockTags.LOGS)) {
				continue;
			}
			out.add(pos);
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (seen.add(next) && level.hasChunkAt(next) && level.getBlockState(next).is(BlockTags.LOGS)) {
					queue.add(next);
				}
			}
		}
		return out;
	}

	private static List<BlockPos> collectLeaves(ServerLevel level, List<BlockPos> logs) {
		Set<BlockPos> logSet = new HashSet<>(logs);
		Set<BlockPos> leaves = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos log : logs) {
			for (Direction dir : Direction.values()) {
				BlockPos next = log.relative(dir);
				if (level.hasChunkAt(next) && level.getBlockState(next).is(BlockTags.LEAVES) && leaves.add(next.immutable())) {
					queue.add(next.immutable());
				}
			}
		}
		while (!queue.isEmpty() && leaves.size() < MAX_LEAVES) {
			BlockPos pos = queue.removeFirst();
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (!level.hasChunkAt(next) || logSet.contains(next) || leaves.size() >= MAX_LEAVES) {
					continue;
				}
				BlockState state = level.getBlockState(next);
				if (state.is(BlockTags.LEAVES) && leaves.add(next.immutable())) {
					int minDist = Integer.MAX_VALUE;
					for (BlockPos log : logs) {
						minDist = Math.min(minDist, next.distManhattan(log));
					}
					if (minDist <= 5) {
						queue.add(next.immutable());
					} else {
						leaves.remove(next);
					}
				}
			}
		}
		return new ArrayList<>(leaves);
	}

	private static boolean looksNatural(ServerLevel level, List<BlockPos> logs) {
		int minY = Integer.MAX_VALUE;
		int maxY = Integer.MIN_VALUE;
		int leafHits = 0;
		int wideBase = 0;
		for (BlockPos pos : logs) {
			minY = Math.min(minY, pos.getY());
			maxY = Math.max(maxY, pos.getY());
		}
		for (BlockPos pos : logs) {
			for (Direction dir : Direction.values()) {
				if (level.getBlockState(pos.relative(dir)).is(BlockTags.LEAVES)) {
					leafHits++;
				}
			}
			if (pos.getY() == minY) {
				for (Direction dir : Direction.Plane.HORIZONTAL) {
					if (level.getBlockState(pos.relative(dir)).is(BlockTags.LOGS)) {
						wideBase++;
					}
				}
			}
		}
		int height = maxY - minY + 1;
		if (height < 3 || leafHits < 2) {
			return false;
		}
		return wideBase < logs.size();
	}

	private static boolean fell(ServerLevel level, List<BlockPos> logs, float nx, float nz) {
		logs.sort((a, b) -> Integer.compare(a.getY(), b.getY()));
		BlockPos base = logs.getFirst();
		List<BlockPos> leaves = collectLeaves(level, logs);
		List<FallingTreeEntity.TreeBlock> parts = new ArrayList<>();
		for (BlockPos pos : logs) {
			parts.add(new FallingTreeEntity.TreeBlock(
					pos.getX() - base.getX(),
					pos.getY() - base.getY(),
					pos.getZ() - base.getZ(),
					level.getBlockState(pos)
			));
		}
		for (BlockPos pos : leaves) {
			parts.add(new FallingTreeEntity.TreeBlock(
					pos.getX() - base.getX(),
					pos.getY() - base.getY(),
					pos.getZ() - base.getZ(),
					level.getBlockState(pos)
			));
		}
		if (parts.size() > FallingTreeEntity.MAX_BLOCKS) {
			return false;
		}
		Direction fallDir = Direction.getNearest(nx, 0.0f, nz);
		if (fallDir.getAxis() == Direction.Axis.Y) {
			fallDir = Direction.EAST;
		}
		FallingTreeEntity entity = FallingTreeEntity.create(level, base, fallDir, parts);
		if (entity == null) {
			return false;
		}
		for (BlockPos pos : leaves) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			budget--;
		}
		for (BlockPos pos : logs) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			budget--;
		}
		return true;
	}
}
