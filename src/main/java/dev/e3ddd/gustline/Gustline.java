package dev.e3ddd.gustline;

import dev.e3ddd.gustline.command.GustlineCommands;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import dev.e3ddd.gustline.network.DetectorSyncPayload;
import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.network.OpenSirenPayload;
import dev.e3ddd.gustline.network.RadarRequestPayload;
import dev.e3ddd.gustline.network.SirenUpdatePayload;
import dev.e3ddd.gustline.network.StormSyncPayload;
import dev.e3ddd.gustline.storm.PortableDetectorSync;
import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import dev.e3ddd.gustline.registry.GustlineBlocks;
import dev.e3ddd.gustline.registry.GustlineEntities;
import dev.e3ddd.gustline.registry.GustlineItemGroups;
import dev.e3ddd.gustline.registry.GustlineItems;
import dev.e3ddd.gustline.registry.GustlineSounds;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormField;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Gustline implements ModInitializer {
	public static final String MOD_ID = "gustline";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		GustlineConfig.load();
		GustlineBlocks.initialize();
		GustlineBlockEntities.initialize();
		GustlineSounds.initialize();
		GustlineEntities.initialize();
		GustlineItems.initialize();
		GustlineItemGroups.initialize();
		PayloadTypeRegistry.playS2C().register(StormSyncPayload.TYPE, StormSyncPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(OpenRadarPayload.TYPE, OpenRadarPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(OpenSirenPayload.TYPE, OpenSirenPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(DetectorSyncPayload.TYPE, DetectorSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RadarRequestPayload.TYPE, RadarRequestPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SirenUpdatePayload.TYPE, SirenUpdatePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RadarRequestPayload.TYPE, (payload, context) -> {
			ServerLevel level = context.player().serverLevel();
			BlockPos origin = new BlockPos(payload.originX(), context.player().blockPosition().getY(), payload.originZ());
			StormField field = StormField.get(level);
			ServerPlayNetworking.send(
					context.player(),
					OpenRadarPayload.from(level, field, RadarMode.byOrdinal(payload.mode()), origin, false)
			);
		});
		ServerPlayNetworking.registerGlobalReceiver(SirenUpdatePayload.TYPE, (payload, context) -> {
			ServerLevel level = context.player().serverLevel();
			BlockPos pos = payload.pos();
			if (!level.isLoaded(pos) || context.player().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0 * 64.0) {
				return;
			}
			if (!(level.getBlockEntity(pos) instanceof SirenBlockEntity siren)) {
				return;
			}
			float volume = Math.max(0.0f, Math.min(1.0f, payload.volume()));
			siren.applySettings(volume, payload.enabled());
			// Block-entity sync only — do not re-open the GUI via OpenSirenPayload
		});
		GustlineCommands.register();
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			StormField.get(level).tick(level);
			PortableDetectorSync.tick(level);
		});
		LOGGER.info("Gustline ready (build {})", Gustline.class.getPackage().getImplementationVersion() != null
				? Gustline.class.getPackage().getImplementationVersion()
				: "dev");
		LOGGER.info("[Gustline] Registered entities: twister={}, meteorite={}, falling_tree={}",
				GustlineEntities.TWISTER, GustlineEntities.METEORITE, GustlineEntities.FALLING_TREE);
		LOGGER.info("[Gustline] Registered blocks: storm_radar, twister_radar, tornado_siren, radar_monitor");
		LOGGER.info("[Gustline] Registered items: storm_whistle, portable_tornado_detector");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
