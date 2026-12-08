package dev.e3ddd.gustline.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public class MeteoriteEntity extends Entity {
	private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(MeteoriteEntity.class, EntityDataSerializers.INT);

	private int life = 20 * 18;
	private boolean impacted;

	public MeteoriteEntity(EntityType<? extends MeteoriteEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SIZE, 3);
	}

	public int getSize() {
		return Mth.clamp(this.entityData.get(SIZE), 1, 20);
	}

	public void setSize(int size) {
		int clamped = Mth.clamp(size, 1, 20);
		this.entityData.set(SIZE, clamped);
		this.life = 20 * (16 + clamped);
	}

	public float explosionPower() {
		return 1.8f + this.getSize() * 0.42f;
	}

	public float visualScale() {
		return 0.6f + this.getSize() * 0.28f;
	}

	public int impactRadius() {
		return Math.max(1, Math.round(this.getSize() * 0.625f));
	}

	public BlockState rockState() {
		return switch ((this.getSize() - 1) / 5) {
			case 0 -> Blocks.MAGMA_BLOCK.defaultBlockState();
			case 1 -> Blocks.BLACKSTONE.defaultBlockState();
			case 2 -> Blocks.OBSIDIAN.defaultBlockState();
			default -> Blocks.DEEPSLATE.defaultBlockState();
		};
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || this.impacted) {
			return;
		}
		if (--this.life <= 0) {
			this.impact(level);
			return;
		}
		double vx = this.getDeltaMovement().x;
		double vy = Math.min(this.getDeltaMovement().y - (0.01 + this.getSize() * 0.0008), -0.08);
		double vz = this.getDeltaMovement().z;
		this.setDeltaMovement(vx, vy, vz);
		this.setPos(this.getX() + vx, this.getY() + vy, this.getZ() + vz);
		this.setYRot(this.getYRot() + 3.0f + this.getSize() * 0.15f);
		this.setXRot(this.getXRot() + 1.8f);
		float scale = this.visualScale();
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(this.getX()), Mth.floor(this.getZ()));
		if (this.getY() <= ground + scale * 0.6) {
			this.impact(level);
		}
	}

	private void impact(ServerLevel level) {
		if (this.impacted) {
			return;
		}
		this.impacted = true;
		double x = this.getX();
		double y = this.getY();
		double z = this.getZ();
		int size = this.getSize();
		float power = this.explosionPower();
		level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 2.8f + size * 0.18f, Math.max(0.35f, 0.9f - size * 0.02f));
		level.explode(this, x, y, z, power, true, Level.ExplosionInteraction.TNT);
		BlockPos center = BlockPos.containing(x, y, z);
		this.carveCrater(level, center);
		this.placeBoulder(level, center);
		this.discard();
	}

	private void carveCrater(ServerLevel level, BlockPos center) {
		int size = this.getSize();
		int radius = this.impactRadius();
		int depth = Math.max(2, Math.round(size * 0.45f));
		int rim = Math.max(1, radius / 5);
		int minY = level.getMinBuildHeight() + 1;
		BlockState scorched = size >= 8 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
		BlockState floor = Blocks.MAGMA_BLOCK.defaultBlockState();
		BlockState rimRock = this.rockState();
		var random = level.getRandom();

		for (int dx = -radius - rim; dx <= radius + rim; dx++) {
			for (int dz = -radius - rim; dz <= radius + rim; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				int wx = center.getX() + dx;
				int wz = center.getZ() + dz;
				if (!level.hasChunk(wx >> 4, wz >> 4)) {
					continue;
				}
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz);
				if (top <= minY) {
					continue;
				}

				if (dist > radius && dist <= radius + rim + 0.35) {
					int raise = 1 + (dist < radius + rim * 0.55 ? 1 : 0);
					if (size >= 10 && dist < radius + 1.2) {
						raise++;
					}
					for (int i = 0; i < raise; i++) {
						BlockPos rimPos = new BlockPos(wx, top + i, wz);
						if (!level.isInWorldBounds(rimPos)) {
							continue;
						}
						BlockState current = level.getBlockState(rimPos);
						if (current.isAir() || current.canBeReplaced() || current.getDestroySpeed(level, rimPos) >= 0.0f) {
							level.setBlock(rimPos, rimRock, 3);
						}
					}
					continue;
				}

				if (dist > radius) {
					continue;
				}

				double t = dist / Math.max(1.0, radius);
				int dig = Math.max(1, (int) Math.round(depth * (1.0 - t * t)));
				for (int i = 0; i <= dig; i++) {
					BlockPos pos = new BlockPos(wx, top - i, wz);
					if (!level.isInWorldBounds(pos) || pos.getY() <= minY) {
						continue;
					}
					BlockState current = level.getBlockState(pos);
					float hardness = current.getDestroySpeed(level, pos);
					if (current.isAir() || hardness < 0.0f) {
						continue;
					}
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				}

				BlockPos floorPos = new BlockPos(wx, Math.max(minY, top - dig), wz);
				if (level.isInWorldBounds(floorPos)) {
					boolean inner = dist <= radius * 0.55;
					level.setBlock(floorPos, inner ? floor : scorched, 3);
					if (inner && dig >= 2) {
						BlockPos under = floorPos.below();
						if (level.isInWorldBounds(under) && level.getBlockState(under).getDestroySpeed(level, under) >= 0.0f) {
							level.setBlock(under, scorched, 3);
						}
					}
				}

				if (random.nextFloat() < 0.2f + size * 0.01f) {
					BlockPos firePos = floorPos.above();
					if (level.isInWorldBounds(firePos) && level.getBlockState(firePos).canBeReplaced()) {
						level.setBlock(firePos, Blocks.FIRE.defaultBlockState(), 3);
					}
				}
			}
		}
	}

	private void placeBoulder(ServerLevel level, BlockPos impact) {
		int size = this.getSize();
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, impact.getX(), impact.getZ());
		int depth = Math.max(2, Math.round(size * 0.45f));
		BlockPos base = new BlockPos(impact.getX(), Math.max(top - Math.max(1, depth / 3), level.getMinBuildHeight() + 1), impact.getZ());
		BlockState rock = this.rockState();
		BlockState shell = size >= 8 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
		int radius = Math.max(1, Math.round(this.impactRadius() * 0.35f));
		int height = Math.max(2, Math.round(size * 0.22f));
		var random = level.getRandom();
		for (int dy = 0; dy <= height; dy++) {
			int layerRadius = Math.max(0, radius - dy / 2);
			int layerSq = layerRadius * layerRadius;
			for (int dx = -layerRadius; dx <= layerRadius; dx++) {
				for (int dz = -layerRadius; dz <= layerRadius; dz++) {
					int distSq = dx * dx + dz * dz;
					if (distSq > layerSq + 1) {
						continue;
					}
					BlockPos pos = base.offset(dx, dy, dz);
					if (!level.isInWorldBounds(pos)) {
						continue;
					}
					BlockState current = level.getBlockState(pos);
					if (!current.isAir() && current.getDestroySpeed(level, pos) < 0.0f) {
						continue;
					}
					boolean edge = distSq >= layerSq;
					if (edge && size >= 4) {
						level.setBlock(pos, shell, 3);
						continue;
					}
					boolean core = distSq <= Math.max(0, layerSq / 4) && dy > 0 && dy < height;
					float oreChance = 0.05f + size * 0.0075f + (core ? 0.09f : 0.0f);
					if (random.nextFloat() < oreChance) {
						level.setBlock(pos, this.pickOre(size, core, random), 3);
					} else {
						level.setBlock(pos, rock, 3);
					}
				}
			}
		}
		if (size >= 5) {
			BlockPos core = base.above(Math.max(0, height / 2));
			if (level.isInWorldBounds(core)) {
				BlockState coreBlock = Blocks.MAGMA_BLOCK.defaultBlockState();
				if (size >= 17 && random.nextFloat() < 0.45f) {
					coreBlock = Blocks.ANCIENT_DEBRIS.defaultBlockState();
				}
				level.setBlock(core, coreBlock, 3);
			}
		}
	}

	private BlockState pickOre(int size, boolean core, net.minecraft.util.RandomSource random) {
		float roll = random.nextFloat();
		boolean deep = size >= 9;
		if (size >= 17) {
			if (core && roll < 0.12f) {
				return Blocks.ANCIENT_DEBRIS.defaultBlockState();
			}
			if (roll < 0.22f) {
				return deep ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState() : Blocks.DIAMOND_ORE.defaultBlockState();
			}
			if (roll < 0.34f) {
				return deep ? Blocks.DEEPSLATE_EMERALD_ORE.defaultBlockState() : Blocks.EMERALD_ORE.defaultBlockState();
			}
			if (roll < 0.5f) {
				return deep ? Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState() : Blocks.GOLD_ORE.defaultBlockState();
			}
			if (roll < 0.68f) {
				return deep ? Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState() : Blocks.LAPIS_ORE.defaultBlockState();
			}
			return deep ? Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState() : Blocks.REDSTONE_ORE.defaultBlockState();
		}
		if (size >= 13) {
			if (core && roll < 0.06f) {
				return Blocks.ANCIENT_DEBRIS.defaultBlockState();
			}
			if (roll < 0.14f) {
				return deep ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState() : Blocks.DIAMOND_ORE.defaultBlockState();
			}
			if (roll < 0.24f) {
				return deep ? Blocks.DEEPSLATE_EMERALD_ORE.defaultBlockState() : Blocks.EMERALD_ORE.defaultBlockState();
			}
			if (roll < 0.42f) {
				return deep ? Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState() : Blocks.GOLD_ORE.defaultBlockState();
			}
			if (roll < 0.62f) {
				return deep ? Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState() : Blocks.LAPIS_ORE.defaultBlockState();
			}
			if (roll < 0.8f) {
				return deep ? Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState() : Blocks.REDSTONE_ORE.defaultBlockState();
			}
			return deep ? Blocks.DEEPSLATE_IRON_ORE.defaultBlockState() : Blocks.IRON_ORE.defaultBlockState();
		}
		if (size >= 9) {
			if (roll < 0.08f) {
				return Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState();
			}
			if (roll < 0.22f) {
				return Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState();
			}
			if (roll < 0.4f) {
				return Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState();
			}
			if (roll < 0.58f) {
				return Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState();
			}
			if (roll < 0.8f) {
				return Blocks.DEEPSLATE_IRON_ORE.defaultBlockState();
			}
			return Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState();
		}
		if (size >= 5) {
			if (roll < 0.08f) {
				return Blocks.GOLD_ORE.defaultBlockState();
			}
			if (roll < 0.28f) {
				return Blocks.IRON_ORE.defaultBlockState();
			}
			if (roll < 0.5f) {
				return Blocks.COPPER_ORE.defaultBlockState();
			}
			if (roll < 0.7f) {
				return Blocks.COAL_ORE.defaultBlockState();
			}
			return Blocks.REDSTONE_ORE.defaultBlockState();
		}
		if (roll < 0.35f) {
			return Blocks.COAL_ORE.defaultBlockState();
		}
		if (roll < 0.65f) {
			return Blocks.COPPER_ORE.defaultBlockState();
		}
		return Blocks.IRON_ORE.defaultBlockState();
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag input) {
		this.setSize(input.contains("size") ? input.getInt("size") : 3);
		this.life = input.getInt("life");
		this.impacted = input.getBoolean("impacted");
		if (this.life <= 0) {
			this.life = 20 * (12 + this.getSize());
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag output) {
		output.putInt("size", this.getSize());
		output.putInt("life", this.life);
		output.putBoolean("impacted", this.impacted);
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}
}
