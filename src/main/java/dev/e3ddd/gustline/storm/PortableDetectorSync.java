package dev.e3ddd.gustline.storm;

import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.network.DetectorSyncPayload;
import dev.e3ddd.gustline.registry.GustlineItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class PortableDetectorSync {
	private PortableDetectorSync() {
	}

	public static void tick(ServerLevel level) {
		int interval = Math.max(5, GustlineConfig.portableDetectorSyncTicks);
		if (level.getGameTime() % interval != 0) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!isHoldingDetector(player)) {
				continue;
			}
			ServerPlayNetworking.send(player, DetectorSyncPayload.from(level, player));
		}
	}

	public static boolean isHoldingDetector(ServerPlayer player) {
		ItemStack main = player.getMainHandItem();
		ItemStack off = player.getOffhandItem();
		return main.is(GustlineItems.PORTABLE_TORNADO_DETECTOR) || off.is(GustlineItems.PORTABLE_TORNADO_DETECTOR);
	}
}
