package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.StormSyncPayload;
import dev.e3ddd.gustline.storm.StormCell;

import java.util.List;

public final class ClientStormView {
	private static float windX;
	private static float windZ;
	private static List<StormCell> cells = List.of();

	private ClientStormView() {
	}

	public static void accept(StormSyncPayload payload) {
		windX = payload.windX();
		windZ = payload.windZ();
		cells = List.copyOf(payload.cells());
	}

	public static float windX() {
		return windX;
	}

	public static float windZ() {
		return windZ;
	}

	public static List<StormCell> cells() {
		return cells;
	}
}
