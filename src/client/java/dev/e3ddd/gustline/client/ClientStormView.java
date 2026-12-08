package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.StormSyncPayload;
import dev.e3ddd.gustline.storm.StormCell;
import net.minecraft.util.Mth;

import java.util.List;

public final class ClientStormView {
	private static float windX;
	private static float windZ;
	private static int windStrength = 1;
	private static float gust;
	private static List<StormCell> cells = List.of();

	private ClientStormView() {
	}

	public static void accept(StormSyncPayload payload) {
		windX = payload.windX();
		windZ = payload.windZ();
		windStrength = Mth.clamp(payload.windStrength(), 1, 10);
		gust = Mth.clamp(payload.gust(), 0.0f, 1.0f);
		cells = List.copyOf(payload.cells());
	}

	public static float windX() {
		return windX;
	}

	public static float windZ() {
		return windZ;
	}

	public static int windStrength() {
		return windStrength;
	}

	public static float gust() {
		return gust;
	}

	public static float estimatedWindSpeed() {
		return windStrength * 3.4f + gust * 8.0f;
	}

	public static List<StormCell> cells() {
		return cells;
	}
}
