package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.TwisterBlip;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RadarMonitorClientCache {
	public record Snapshot(
			RadarMode mode,
			int originX,
			int originZ,
			float windX,
			float windZ,
			int windStrength,
			float gust,
			List<StormCell> cells,
			List<TwisterBlip> twisters,
			long receivedMs
	) {
	}

	private static final Map<Long, Snapshot> BY_RADAR = new ConcurrentHashMap<>();

	private RadarMonitorClientCache() {
	}

	private static long key(BlockPos pos, RadarMode mode) {
		return (pos.asLong() << 1) ^ mode.ordinal();
	}

	public static void accept(OpenRadarPayload payload) {
		BlockPos origin = new BlockPos(payload.originX(), 0, payload.originZ());
		BY_RADAR.put(key(origin, payload.radarMode()), new Snapshot(
				payload.radarMode(),
				payload.originX(),
				payload.originZ(),
				payload.windX(),
				payload.windZ(),
				payload.windStrength(),
				payload.gust(),
				new ArrayList<>(payload.cells()),
				new ArrayList<>(payload.twisters()),
				System.currentTimeMillis()
		));
	}

	public static Snapshot get(BlockPos radarPos, RadarMode mode) {
		for (Snapshot snap : BY_RADAR.values()) {
			if (snap.mode() == mode && snap.originX() == radarPos.getX() && snap.originZ() == radarPos.getZ()) {
				return snap;
			}
		}
		return null;
	}

	public static void clear() {
		BY_RADAR.clear();
	}
}
