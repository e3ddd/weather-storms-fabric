package dev.e3ddd.gustline.block;

import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class RadarBlockEntity extends BlockEntity {
	public RadarBlockEntity(BlockPos pos, BlockState state) {
		super(GustlineBlockEntities.RADAR, pos, state);
	}
}
