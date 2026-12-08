package dev.e3ddd.gustline.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Rigid whole-tree fall animation. One entity rotates trunk+canopy together; no FallingBlockEntity.
 */
public class FallingTreeEntity extends Entity {
	public static final int FALL_TICKS = 28;
	public static final int MAX_CONCURRENT = 3;
	public static final int MAX_BLOCKS = 96;

	private static final EntityDataAccessor<CompoundTag> TREE_DATA =
			SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.COMPOUND_TAG);
	private static final EntityDataAccessor<Integer> FALL_DIR =
			SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> AGE =
			SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.INT);

	private final List<TreeBlock> blocks = new ArrayList<>();
	private boolean landed;
	private Direction fallDirection = Direction.EAST;

	public record TreeBlock(int dx, int dy, int dz, BlockState state) {
	}

	public FallingTreeEntity(EntityType<? extends FallingTreeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	public static FallingTreeEntity create(ServerLevel level, BlockPos base, Direction fallDir, List<TreeBlock> parts) {
		if (parts.isEmpty() || parts.size() > MAX_BLOCKS) {
			return null;
		}
		long active = level.getEntitiesOfClass(FallingTreeEntity.class, new AABB(base).inflate(256.0)).stream()
				.filter(e -> !e.landed)
				.count();
		if (active >= MAX_CONCURRENT) {
			return null;
		}
		FallingTreeEntity entity = new FallingTreeEntity(dev.e3ddd.gustline.registry.GustlineEntities.FALLING_TREE, level);
		entity.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
		entity.fallDirection = fallDir;
		entity.entityData.set(FALL_DIR, fallDir.get3DDataValue());
		entity.blocks.clear();
		entity.blocks.addAll(parts);
		entity.entityData.set(TREE_DATA, entity.writeBlocksTag());
		entity.entityData.set(AGE, 0);
		level.addFreshEntity(entity);
		return entity;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(TREE_DATA, new CompoundTag());
		builder.define(FALL_DIR, Direction.EAST.get3DDataValue());
		builder.define(AGE, 0);
	}

	public Direction fallDirection() {
		return Direction.from3DDataValue(this.entityData.get(FALL_DIR));
	}

	public int age() {
		return this.entityData.get(AGE);
	}

	public float fallProgress(float partialTick) {
		return Mth.clamp((this.age() + partialTick) / (float) FALL_TICKS, 0.0f, 1.0f);
	}

	public List<TreeBlock> clientBlocks() {
		if (!this.blocks.isEmpty()) {
			return this.blocks;
		}
		this.readBlocksTag(this.entityData.get(TREE_DATA));
		return this.blocks;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			if (this.blocks.isEmpty()) {
				this.readBlocksTag(this.entityData.get(TREE_DATA));
			}
			return;
		}
		if (this.landed) {
			this.discard();
			return;
		}
		int age = this.age() + 1;
		this.entityData.set(AGE, age);
		if (age >= FALL_TICKS) {
			this.placeFallen((ServerLevel) this.level());
			this.landed = true;
			this.discard();
		}
	}

	private void placeFallen(ServerLevel level) {
		if (this.blocks.isEmpty()) {
			this.readBlocksTag(this.entityData.get(TREE_DATA));
		}
		Direction dir = this.fallDirection();
		BlockPos base = BlockPos.containing(this.getX(), this.getY(), this.getZ());
		for (TreeBlock part : this.blocks) {
			BlockPos dest = mapFallen(base, part.dx, part.dy, part.dz, dir);
			if (!level.hasChunkAt(dest)) {
				Block.dropResources(part.state, level, base);
				continue;
			}
			dest = settle(level, dest);
			if (dest == null) {
				Block.dropResources(part.state, level, base);
				continue;
			}
			BlockState place = orientState(part.state, dir);
			level.setBlock(dest, place, Block.UPDATE_ALL);
		}
	}

	private static BlockPos settle(ServerLevel level, BlockPos dest) {
		if (canPlace(level, dest)) {
			return dest;
		}
		for (int dy = 1; dy <= 3; dy++) {
			BlockPos up = dest.above(dy);
			if (canPlace(level, up)) {
				return up;
			}
		}
		for (int dy = 1; dy <= 4; dy++) {
			BlockPos down = dest.below(dy);
			if (canPlace(level, down) && !level.getBlockState(down.below()).canBeReplaced()) {
				return down;
			}
		}
		return null;
	}

	private static boolean canPlace(ServerLevel level, BlockPos pos) {
		if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) != null) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return state.canBeReplaced() || state.isAir();
	}

	public static BlockPos mapFallen(BlockPos base, int dx, int dy, int dz, Direction dir) {
		int nx;
		int ny;
		int nz;
		switch (dir) {
			case WEST -> {
				nx = -dy;
				ny = dx;
				nz = dz;
			}
			case SOUTH -> {
				nx = dx;
				ny = -dz;
				nz = dy;
			}
			case NORTH -> {
				nx = dx;
				ny = dz;
				nz = -dy;
			}
			default -> { // EAST
				nx = dy;
				ny = -dx;
				nz = dz;
			}
		}
		return base.offset(nx, ny, nz);
	}

	private static BlockState orientState(BlockState state, Direction fallDir) {
		if (state.hasProperty(RotatedPillarBlock.AXIS)) {
			Direction.Axis axis = fallDir.getAxis() == Direction.Axis.X ? Direction.Axis.X : Direction.Axis.Z;
			if (fallDir.getAxis() == Direction.Axis.Z) {
				axis = Direction.Axis.Z;
			} else {
				axis = Direction.Axis.X;
			}
			state = state.setValue(RotatedPillarBlock.AXIS, axis);
		}
		if (state.hasProperty(LeavesBlock.PERSISTENT)) {
			state = state.setValue(LeavesBlock.PERSISTENT, true);
		}
		if (state.hasProperty(LeavesBlock.DISTANCE)) {
			state = state.setValue(LeavesBlock.DISTANCE, 1);
		}
		return state;
	}

	private CompoundTag writeBlocksTag() {
		CompoundTag root = new CompoundTag();
		ListTag list = new ListTag();
		for (TreeBlock part : this.blocks) {
			CompoundTag entry = new CompoundTag();
			entry.putByte("x", (byte) part.dx);
			entry.putByte("y", (byte) part.dy);
			entry.putByte("z", (byte) part.dz);
			entry.putInt("s", Block.BLOCK_STATE_REGISTRY.getId(part.state));
			list.add(entry);
		}
		root.put("b", list);
		return root;
	}

	private void readBlocksTag(CompoundTag root) {
		this.blocks.clear();
		if (root == null || !root.contains("b", Tag.TAG_LIST)) {
			return;
		}
		ListTag list = root.getList("b", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size() && i < MAX_BLOCKS; i++) {
			CompoundTag entry = list.getCompound(i);
			BlockState state = Block.BLOCK_STATE_REGISTRY.byId(entry.getInt("s"));
			if (state == null || state.isAir()) {
				continue;
			}
			this.blocks.add(new TreeBlock(entry.getByte("x"), entry.getByte("y"), entry.getByte("z"), state));
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.entityData.set(FALL_DIR, tag.getInt("fall_dir"));
		this.entityData.set(AGE, tag.getInt("age"));
		if (tag.contains("tree", Tag.TAG_COMPOUND)) {
			this.entityData.set(TREE_DATA, tag.getCompound("tree"));
			this.readBlocksTag(tag.getCompound("tree"));
		}
		this.landed = tag.getBoolean("landed");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putInt("fall_dir", this.entityData.get(FALL_DIR));
		tag.putInt("age", this.age());
		tag.put("tree", this.writeBlocksTag());
		tag.putBoolean("landed", this.landed);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	public Vec3 pivot() {
		return new Vec3(this.getX(), this.getY(), this.getZ());
	}
}
