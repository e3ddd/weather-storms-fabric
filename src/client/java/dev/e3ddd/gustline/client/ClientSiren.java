package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.OpenSirenPayload;
import net.minecraft.client.Minecraft;

public final class ClientSiren {
	private ClientSiren() {
	}

	public static void openOrUpdate(OpenSirenPayload payload) {
		Minecraft client = Minecraft.getInstance();
		if (client.screen instanceof SirenScreen screen) {
			screen.accept(payload);
			return;
		}
		// Only open from an explicit open packet while no siren screen is active
		client.setScreen(new SirenScreen(payload));
	}
}
