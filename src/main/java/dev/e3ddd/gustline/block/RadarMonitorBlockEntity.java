package dev.e3ddd.gustline.block;

import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import dev.e3ddd.gustline.registry.GustlineBlocks;
import dev.e3ddd.gustline.storm.RadarMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

public class RadarMonitorBlockEntity extends BlockEntity {
	private boolean formed;
	private boolean controller;
	@Nullable
	private BlockPos controllerPos;
	@Nullable
	private BlockPos linkedRadarPos;
	private int linkedMode = -1;
	private int linkCheckTicker;

	public RadarMonitorBlockEntity(BlockPos pos, BlockState state) {
		super(GustlineBlockEntities.RADAR_MONITOR, pos, state);
	}

	public boolean isFormed() {
		return this.formed;
	}

	public boolean isController() {
		return this.controller;
	}

	@Nullable
	public BlockPos getControllerPos() {
		return this.controllerPos;
	}

	@Nullable
	public BlockPos getLinkedRadarPos() {
		return this.linkedRadarPos;
	}

	@Nullable
	public RadarMode getLinkedMode() {
		return this.linkedMode < 0 ? null : RadarMode.byOrdinal(this.linkedMode);
	}

	public boolean hasRadarSignal() {
		return this.formed && this.controller && this.linkedRadarPos != null && this.linkedMode >= 0;
	}

	public void setMultiblock(boolean formed, boolean controller, BlockPos controllerPos) {
		this.formed = formed;
		this.controller = controller;
		this.controllerPos = controllerPos.immutable();
		if (!controller) {
			this.linkedRadarPos = null;
			this.linkedMode = -1;
		}
		this.setChanged();
		this.sync();
	}

	public void clearMultiblock() {
		this.formed = false;
		this.controller = false;
		this.controllerPos = null;
		this.linkedRadarPos = null;
		this.linkedMode = -1;
		this.setChanged();
		this.sync();
	}

	public void onRemoved() {
		if (this.level == null || this.level.isClientSide) {
			return;
		}
		if (this.formed && this.controllerPos != null) {
			RadarMonitorMultiblock.dissolve(this.level, this.controllerPos);
		}
	}

	public void refreshRadarLink() {
		if (this.level == null || this.level.isClientSide || !this.formed || !this.controller) {
			return;
		}
		Direction facing = this.getBlockState().getValue(RadarMonitorBlock.FACING);
		RadarMonitorMultiblock.RadarLink link = RadarMonitorMultiblock.findLinkedRadar(this.level, this.worldPosition, facing);
		BlockPos newPos = link == null ? null : link.pos();
		int newMode = link == null ? -1 : link.mode().ordinal();
		if ((newPos == null) != (this.linkedRadarPos == null)
				|| (newPos != null && !newPos.equals(this.linkedRadarPos))
				|| newMode != this.linkedMode) {
			this.linkedRadarPos = newPos;
			this.linkedMode = newMode;
			this.setChanged();
			this.sync();
		}
	}

	public static void tick(Level level, BlockPos pos, BlockState state, RadarMonitorBlockEntity be) {
		if (level.isClientSide || !be.formed || !be.controller) {
			return;
		}
		if (++be.linkCheckTicker >= 20) {
			be.linkCheckTicker = 0;
			be.refreshRadarLink();
			if (be.linkedRadarPos != null) {
				BlockState radarState = level.getBlockState(be.linkedRadarPos);
				if (!radarState.is(GustlineBlocks.STORM_RADAR) && !radarState.is(GustlineBlocks.TWISTER_RADAR)) {
					be.linkedRadarPos = null;
					be.linkedMode = -1;
					be.setChanged();
					be.sync();
				}
			}
		}
	}

	public AABB getRenderBoundingBox() {
		if (this.formed && this.controller) {
			return new AABB(this.worldPosition).inflate(1.5, 1.5, 1.5);
		}
		return new AABB(this.worldPosition);
	}

	private void sync() {
		if (this.level instanceof ServerLevel serverLevel) {
			BlockState state = this.getBlockState();
			serverLevel.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.formed = tag.getBoolean("formed");
		this.controller = tag.getBoolean("controller");
		this.controllerPos = tag.contains("controller_pos")
				? NbtUtils.readBlockPos(tag, "controller_pos").orElse(null)
				: null;
		this.linkedRadarPos = tag.contains("linked_radar")
				? NbtUtils.readBlockPos(tag, "linked_radar").orElse(null)
				: null;
		this.linkedMode = tag.contains("linked_mode") ? tag.getInt("linked_mode") : -1;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putBoolean("formed", this.formed);
		tag.putBoolean("controller", this.controller);
		if (this.controllerPos != null) {
			tag.put("controller_pos", NbtUtils.writeBlockPos(this.controllerPos));
		}
		if (this.linkedRadarPos != null) {
			tag.put("linked_radar", NbtUtils.writeBlockPos(this.linkedRadarPos));
		}
		tag.putInt("linked_mode", this.linkedMode);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		this.saveAdditional(tag, registries);
		return tag;
	}

	@Nullable
	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
