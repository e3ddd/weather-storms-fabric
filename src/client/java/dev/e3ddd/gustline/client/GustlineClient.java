package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.network.DetectorSyncPayload;
import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.network.OpenSirenPayload;
import dev.e3ddd.gustline.network.StormSyncPayload;
import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import dev.e3ddd.gustline.registry.GustlineBlocks;
import dev.e3ddd.gustline.registry.GustlineEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import org.lwjgl.glfw.GLFW;

public final class GustlineClient implements ClientModInitializer {
	private static KeyMapping openSettingsKey;

	@Override
	public void onInitializeClient() {
		GustlineShaders.register();
		TwisterVolumeRenderer.register();
		StormAtmosphere.register();
		ClientPortableDetector.register();
		ModelLoadingPlugin.register(ctx -> ctx.addModels(RadarBlockEntityRenderer.ANTENNA_MODEL));
		EntityRendererRegistry.register(GustlineEntities.TWISTER, TwisterRenderer::new);
		EntityRendererRegistry.register(GustlineEntities.METEORITE, MeteoriteRenderer::new);
		EntityRendererRegistry.register(GustlineEntities.FALLING_TREE, FallingTreeRenderer::new);
		Gustline.LOGGER.info("[Gustline] Client init: MeteoriteRenderer bound to {}", GustlineEntities.METEORITE);
		BlockEntityRenderers.register(GustlineBlockEntities.RADAR, RadarBlockEntityRenderer::new);
		BlockEntityRenderers.register(GustlineBlockEntities.SIREN, SirenBlockEntityRenderer::new);
		BlockEntityRenderers.register(GustlineBlockEntities.RADAR_MONITOR, RadarMonitorBlockEntityRenderer::new);
		BlockRenderLayerMap.INSTANCE.putBlock(GustlineBlocks.STORM_RADAR, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(GustlineBlocks.TWISTER_RADAR, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(GustlineBlocks.TORNADO_SIREN, RenderType.cutout());
		openSettingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.gustline.settings",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_UNKNOWN,
				"key.categories.gustline"
		));
		ClientPlayNetworking.registerGlobalReceiver(StormSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientStormView.accept(payload))
		);
		ClientPlayNetworking.registerGlobalReceiver(OpenRadarPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientRadar.openOrUpdate(payload))
		);
		ClientPlayNetworking.registerGlobalReceiver(OpenSirenPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientSiren.openOrUpdate(payload))
		);
		ClientPlayNetworking.registerGlobalReceiver(DetectorSyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientPortableDetector.accept(payload))
		);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null) {
				RadarMonitorBlockEntityRenderer.clearAll();
			}
			while (openSettingsKey.consumeClick()) {
				client.setScreen(new GustlineOptionsScreen(client.screen));
			}
			StormVisuals.tick(client);
			StormAtmosphere.tick(client);
			SirenSoundManager.tick(client);
			ClientPortableDetector.tick(client);
		});
	}
}
