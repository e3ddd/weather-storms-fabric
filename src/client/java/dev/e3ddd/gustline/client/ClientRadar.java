package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.OpenRadarPayload;
import net.minecraft.client.Minecraft;

public final class ClientRadar {
	private ClientRadar() {
	}

	public static void openOrUpdate(OpenRadarPayload payload) {
		RadarMonitorClientCache.accept(payload);
		Minecraft client = Minecraft.getInstance();
		if (client.screen instanceof RadarScreen screen) {
			screen.accept(payload);
			return;
		}
		if (payload.openScreen()) {
			client.setScreen(new RadarScreen(payload));
		}
	}
}
