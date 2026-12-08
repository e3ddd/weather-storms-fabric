package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.block.RadarMonitorBlock;
import dev.e3ddd.gustline.block.RadarMonitorBlockEntity;
import dev.e3ddd.gustline.network.RadarRequestPayload;
import dev.e3ddd.gustline.storm.RadarMode;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class RadarMonitorBlockEntityRenderer implements BlockEntityRenderer<RadarMonitorBlockEntity> {
	private static final int TEX = RadarDisplayPainter.SIZE;
	private static final long FRAME_INTERVAL_MS = 100L;
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final float TEXT_SCALE = 0.045f * 0.22f;
	private static final Map<BlockPos, DisplayState> DISPLAYS = new HashMap<>();

	private static final class DisplayState {
		final DynamicTexture texture;
		final ResourceLocation id;
		final int[] pixels = new int[TEX * TEX];
		RadarDisplayPainter.Overlay overlay = RadarDisplayPainter.Overlay.empty();
		long lastPaintMs;
		long lastRequestMs;
		boolean released;

		DisplayState(BlockPos pos) {
			this.texture = new DynamicTexture(TEX, TEX, false);
			this.id = Gustline.id("monitor_display/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ());
			Minecraft.getInstance().getTextureManager().register(this.id, this.texture);
		}

		void release() {
			if (this.released) {
				return;
			}
			this.released = true;
			Minecraft.getInstance().getTextureManager().release(this.id);
			this.texture.close();
		}
	}

	public RadarMonitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
	}

	public static void clearAll() {
		for (DisplayState state : DISPLAYS.values()) {
			state.release();
		}
		DISPLAYS.clear();
		RadarMonitorClientCache.clear();
	}

	@Override
	public boolean shouldRenderOffScreen(RadarMonitorBlockEntity be) {
		return be.isController() && be.isFormed();
	}

	@Override
	public int getViewDistance() {
		return 96;
	}

	@Override
	public boolean shouldRender(RadarMonitorBlockEntity be, Vec3 cameraPos) {
		if (!be.isController() || !be.isFormed()) {
			return false;
		}
		return be.getBlockPos().closerToCenterThan(cameraPos, this.getViewDistance());
	}

	@Override
	public void render(RadarMonitorBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
		if (!be.isController() || !be.isFormed() || be.getLevel() == null) {
			return;
		}

		BlockPos pos = be.getBlockPos().immutable();
		DisplayState state = DISPLAYS.get(pos);
		if (state == null || state.released) {
			state = new DisplayState(pos);
			DISPLAYS.put(pos, state);
		}

		long now = System.currentTimeMillis();
		boolean hasSignal = be.hasRadarSignal();
		RadarMode mode = be.getLinkedMode();
		BlockPos radarPos = be.getLinkedRadarPos();

		if (hasSignal && radarPos != null && mode != null && now - state.lastRequestMs >= 1000L) {
			state.lastRequestMs = now;
			ClientPlayNetworking.send(new RadarRequestPayload(mode.ordinal(), radarPos.getX(), radarPos.getZ()));
		}

		if (now - state.lastPaintMs >= FRAME_INTERVAL_MS) {
			state.lastPaintMs = now;
			long gameTime = be.getLevel().getGameTime();
			if (!hasSignal || radarPos == null || mode == null) {
				state.overlay = RadarDisplayPainter.paintNoSignal(state.pixels, gameTime);
			} else {
				RadarMonitorClientCache.Snapshot snap = RadarMonitorClientCache.get(radarPos, mode);
				if (snap == null) {
					state.overlay = RadarDisplayPainter.paintNoSignal(state.pixels, gameTime);
				} else {
					state.overlay = RadarDisplayPainter.paint(
							state.pixels,
							snap.mode(),
							snap.originX(),
							snap.originZ(),
							snap.windX(),
							snap.windZ(),
							snap.cells(),
							snap.twisters(),
							gameTime
					);
				}
			}
			var image = state.texture.getPixels();
			if (image != null) {
				for (int y = 0; y < TEX; y++) {
					for (int x = 0; x < TEX; x++) {
						int argb = state.pixels[y * TEX + x];
						int a = (argb >>> 24) & 0xFF;
						int r = (argb >>> 16) & 0xFF;
						int g = (argb >>> 8) & 0xFF;
						int b = argb & 0xFF;
						image.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
					}
				}
				state.texture.upload();
			}
		}

		Direction facing = be.getBlockState().getValue(RadarMonitorBlock.FACING);
		float inset = 0.06f;
		float zDisplay = 1.0f + 0.012f;
		float zText = zDisplay + 0.02f;
		float x0 = -1.0f + inset;
		float x1 = 2.0f - inset;
		float y0 = -1.0f + inset;
		float y1 = 2.0f - inset;

		poseStack.pushPose();
		poseStack.translate(0.5, 0.5, 0.5);
		poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		poseStack.translate(-0.5, -0.5, -0.5);

		PoseStack.Pose pose = poseStack.last();
		Matrix4f mat = pose.pose();
		VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(state.id));
		vertex(consumer, pose, mat, x0, y0, zDisplay, 0f, 1f, FULL_BRIGHT);
		vertex(consumer, pose, mat, x1, y0, zDisplay, 1f, 1f, FULL_BRIGHT);
		vertex(consumer, pose, mat, x1, y1, zDisplay, 1f, 0f, FULL_BRIGHT);
		vertex(consumer, pose, mat, x0, y1, zDisplay, 0f, 0f, FULL_BRIGHT);

		Font font = Minecraft.getInstance().font;
		for (RadarDisplayPainter.TextLabel label : state.overlay.labels()) {
			drawWorldText(poseStack, buffer, font, label, x0, y0, x1, y1, zText);
		}

		poseStack.popPose();
		prune(be.getLevel().getGameTime());
	}

	private static void drawWorldText(
			PoseStack poseStack,
			MultiBufferSource buffer,
			Font font,
			RadarDisplayPainter.TextLabel label,
			float x0,
			float y0,
			float x1,
			float y1,
			float z
	) {
		Component text = label.text();
		float u = Math.max(0f, Math.min(1f, label.u()));
		float v = Math.max(0f, Math.min(1f, label.v()));
		float worldX = x0 + u * (x1 - x0);
		float worldY = y1 - v * (y1 - y0);

		poseStack.pushPose();
		poseStack.translate(worldX, worldY, z);
		poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);

		float x = 0f;
		if (label.centered()) {
			x = -font.width(text) * 0.5f;
		}

		int color = label.color() | 0xFF000000;
		font.drawInBatch(
				text,
				x,
				0f,
				color,
				false,
				poseStack.last().pose(),
				buffer,
				Font.DisplayMode.SEE_THROUGH,
				0,
				FULL_BRIGHT
		);
		poseStack.popPose();
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f mat,
							   float x, float y, float z, float u, float v, int light) {
		consumer.addVertex(mat, x, y, z)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, 0f, 0f, 1f);
	}

	private static void prune(long gameTime) {
		if (gameTime % 80 != 0) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			clearAll();
			return;
		}
		Iterator<Map.Entry<BlockPos, DisplayState>> it = DISPLAYS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, DisplayState> e = it.next();
			if (!(client.level.getBlockEntity(e.getKey()) instanceof RadarMonitorBlockEntity mon)
					|| !mon.isController() || !mon.isFormed()) {
				e.getValue().release();
				it.remove();
			}
		}
	}
}
