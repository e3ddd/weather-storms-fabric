package dev.e3ddd.gustline.block;

import dev.e3ddd.gustline.registry.GustlineBlocks;
import dev.e3ddd.gustline.storm.RadarMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class RadarMonitorMultiblock {
	private RadarMonitorMultiblock() {
	}

	public static Direction rightOf(Direction facing) {
		return facing.getClockWise();
	}

	public static BlockPos partPos(BlockPos center, Direction facing, int right, int up) {
		return center.relative(rightOf(facing), right).above(up);
	}

	public static boolean isValidStructure(Level level, BlockPos center, Direction facing) {
		for (int r = -1; r <= 1; r++) {
			for (int u = -1; u <= 1; u++) {
				BlockPos p = partPos(center, facing, r, u);
				BlockState state = level.getBlockState(p);
				if (!state.is(GustlineBlocks.RADAR_MONITOR) || state.getValue(RadarMonitorBlock.FACING) != facing) {
					return false;
				}
			}
		}
		return true;
	}

	public static boolean canClaim(Level level, BlockPos center, Direction facing) {
		for (int r = -1; r <= 1; r++) {
			for (int u = -1; u <= 1; u++) {
				BlockPos p = partPos(center, facing, r, u);
				if (!(level.getBlockEntity(p) instanceof RadarMonitorBlockEntity be)) {
					return false;
				}
				if (be.isFormed() && be.getControllerPos() != null && !be.getControllerPos().equals(center)) {
					return false;
				}
			}
		}
		return true;
	}

	public static void form(Level level, BlockPos center, Direction facing) {
		for (int r = -1; r <= 1; r++) {
			for (int u = -1; u <= 1; u++) {
				BlockPos p = partPos(center, facing, r, u);
				if (level.getBlockEntity(p) instanceof RadarMonitorBlockEntity be) {
					boolean controller = r == 0 && u == 0;
					be.setMultiblock(true, controller, center);
				}
			}
		}
		if (level.getBlockEntity(center) instanceof RadarMonitorBlockEntity controller) {
			controller.refreshRadarLink();
		}
	}

	public static void dissolve(Level level, BlockPos controllerPos) {
		if (!(level.getBlockEntity(controllerPos) instanceof RadarMonitorBlockEntity controller) || !controller.isFormed()) {
			return;
		}
		Direction facing = level.getBlockState(controllerPos).getValue(RadarMonitorBlock.FACING);
		for (int r = -1; r <= 1; r++) {
			for (int u = -1; u <= 1; u++) {
				BlockPos p = partPos(controllerPos, facing, r, u);
				if (level.getBlockEntity(p) instanceof RadarMonitorBlockEntity be) {
					if (controllerPos.equals(be.getControllerPos()) || p.equals(controllerPos)) {
						be.clearMultiblock();
					}
				}
			}
		}
	}

	public static void revalidateAround(Level level, BlockPos origin) {
		if (level.isClientSide) {
			return;
		}
		// Dissolve any incomplete controllers near origin
		for (BlockPos check : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(2, 2, 2))) {
			if (level.getBlockEntity(check) instanceof RadarMonitorBlockEntity be && be.isController() && be.isFormed()) {
				Direction facing = level.getBlockState(check).getValue(RadarMonitorBlock.FACING);
				if (!isValidStructure(level, check, facing)) {
					dissolve(level, check.immutable());
				}
			}
		}
		// Try form new structures containing origin
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (int r = -1; r <= 1; r++) {
				for (int u = -1; u <= 1; u++) {
					BlockPos center = origin.relative(rightOf(facing), -r).below(u);
					BlockState centerState = level.getBlockState(center);
					if (!centerState.is(GustlineBlocks.RADAR_MONITOR) || centerState.getValue(RadarMonitorBlock.FACING) != facing) {
						continue;
					}
					if (!(level.getBlockEntity(center) instanceof RadarMonitorBlockEntity centerBe)) {
						continue;
					}
					if (centerBe.isFormed() && centerBe.isController()) {
						continue;
					}
					if (isValidStructure(level, center, facing) && canClaim(level, center, facing)) {
						form(level, center.immutable(), facing);
					}
				}
			}
		}
		// Refresh radar links for nearby controllers
		for (BlockPos check : BlockPos.betweenClosed(origin.offset(-3, -3, -3), origin.offset(3, 3, 3))) {
			if (level.getBlockEntity(check) instanceof RadarMonitorBlockEntity be && be.isController() && be.isFormed()) {
				be.refreshRadarLink();
			}
		}
	}

	public static record RadarLink(BlockPos pos, RadarMode mode) {
	}

	public static RadarLink findLinkedRadar(Level level, BlockPos center, Direction facing) {
		List<RadarLink> found = new ArrayList<>();
		for (int r = -1; r <= 1; r++) {
			for (int u = -1; u <= 1; u++) {
				BlockPos part = partPos(center, facing, r, u);
				for (Direction dir : Direction.values()) {
					BlockPos adj = part.relative(dir);
					BlockState state = level.getBlockState(adj);
					if (state.is(GustlineBlocks.STORM_RADAR)) {
						found.add(new RadarLink(adj.immutable(), RadarMode.STORM));
					} else if (state.is(GustlineBlocks.TWISTER_RADAR)) {
						found.add(new RadarLink(adj.immutable(), RadarMode.TWISTER));
					}
				}
			}
		}
		if (found.isEmpty()) {
			return null;
		}
		found.sort(Comparator
				.comparingInt((RadarLink l) -> l.pos().distManhattan(center))
				.thenComparingInt(l -> l.pos().getX())
				.thenComparingInt(l -> l.pos().getY())
				.thenComparingInt(l -> l.pos().getZ())
				.thenComparingInt(l -> l.mode() == RadarMode.STORM ? 0 : 1));
		return found.get(0);
	}
}
