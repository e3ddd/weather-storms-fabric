package dev.e3ddd.gustline.block;

import com.mojang.serialization.MapCodec;
import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormField;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class RadarBlock extends BaseEntityBlock {
	private static final VoxelShape SHAPE = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
			Block.box(2.0, 2.0, 2.0, 14.0, 11.0, 14.0),
			Block.box(6.0, 11.0, 6.0, 10.0, 14.0, 10.0)
	);

	private final RadarMode mode;

	public RadarBlock(RadarMode mode, Properties properties) {
		super(properties);
		this.mode = mode;
	}

	public RadarMode mode() {
		return this.mode;
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(props -> new RadarBlock(this.mode, props));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new RadarBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
			StormField field = StormField.get(serverLevel);
			ServerPlayNetworking.send(serverPlayer, OpenRadarPayload.from(serverLevel, field, this.mode, pos, true));
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
