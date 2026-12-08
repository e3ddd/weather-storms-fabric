package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.mixin.client.ItemInHandRendererAccessor;
import dev.e3ddd.gustline.network.DetectorSyncPayload;
import dev.e3ddd.gustline.registry.GustlineItems;
import dev.e3ddd.gustline.storm.TwisterBlip;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public final class ClientPortableDetector {
	private static final int TEX = RadarDisplayPainter.SIZE;
	private static final ResourceLocation BODY_TEX = ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
	private static final int FULL_BRIGHT = 0xF000F0;

	private static DynamicTexture texture;
	private static ResourceLocation textureId;
	private static final int[] pixels = new int[TEX * TEX];
	private static List<TwisterBlip> serverBlips = List.of();
	private static List<TwisterBlip> renderBlips = new ArrayList<>();
	private static double originX;
	private static double originZ;
	private static float yaw;
	private static long lastBeepGameTime = Long.MIN_VALUE;
	private static boolean holding;
	private static float raiseAmount;
	private static float raiseAmountO;
	private static InteractionHand inspectionHand = InteractionHand.MAIN_HAND;

	private ClientPortableDetector() {
	}

	public static void register() {
		BuiltinItemRendererRegistry.INSTANCE.register(GustlineItems.PORTABLE_TORNADO_DETECTOR, ClientPortableDetector::render);
	}

	public static float getRaiseAmount() {
		Minecraft client = Minecraft.getInstance();
		float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
		return Mth.lerp(partial, raiseAmountO, raiseAmount);
	}

	public static InteractionHand getInspectionHand(Player player) {
		if (player == null) {
			return null;
		}
		if (player.isUsingItem() && player.getUseItem().is(GustlineItems.PORTABLE_TORNADO_DETECTOR)) {
			return player.getUsedItemHand();
		}
		if (raiseAmount > 0.01f || raiseAmountO > 0.01f) {
			return inspectionHand;
		}
		return null;
	}

	public static boolean shouldRenderTwoHanded(Player player, InteractionHand hand, ItemStack stack) {
		if (player == null || !stack.is(GustlineItems.PORTABLE_TORNADO_DETECTOR)) {
			return false;
		}
		if (getRaiseAmount() <= 0.001f) {
			return false;
		}
		InteractionHand active = getInspectionHand(player);
		return active == hand;
	}

	public static void accept(DetectorSyncPayload payload) {
		originX = payload.playerX();
		originZ = payload.playerZ();
		yaw = payload.yaw();
		serverBlips = List.copyOf(payload.twisters());
		if (renderBlips.isEmpty()) {
			renderBlips = new ArrayList<>(serverBlips);
		}
	}

	public static void tick(Minecraft client) {
		raiseAmountO = raiseAmount;
		if (client.level == null || client.player == null) {
			holding = false;
			raiseAmount = 0f;
			renderBlips.clear();
			serverBlips = List.of();
			return;
		}
		ItemStack main = client.player.getMainHandItem();
		ItemStack off = client.player.getOffhandItem();
		holding = main.is(GustlineItems.PORTABLE_TORNADO_DETECTOR) || off.is(GustlineItems.PORTABLE_TORNADO_DETECTOR);
		if (!holding) {
			raiseAmount += (0f - raiseAmount) * 0.35f;
			renderBlips.clear();
			serverBlips = List.of();
			return;
		}

		boolean raising = client.player.isUsingItem()
				&& client.player.getUseItem().is(GustlineItems.PORTABLE_TORNADO_DETECTOR)
				&& client.screen == null;
		if (raising) {
			inspectionHand = client.player.getUsedItemHand();
		}
		float target = raising ? 1f : 0f;
		raiseAmount += (target - raiseAmount) * (raising ? 0.28f : 0.32f);

		if (renderBlips.size() != serverBlips.size()) {
			renderBlips = new ArrayList<>(serverBlips);
		} else {
			for (int i = 0; i < renderBlips.size(); i++) {
				TwisterBlip from = renderBlips.get(i);
				TwisterBlip to = serverBlips.get(i);
				renderBlips.set(i, new TwisterBlip(
						Mth.lerp(0.35, from.x(), to.x()),
						Mth.lerp(0.35, from.z(), to.z()),
						Mth.lerp(0.35, from.vx(), to.vx()),
						Mth.lerp(0.35, from.vz(), to.vz()),
						to.size(),
						to.predicted()
				));
			}
		}

		if (GustlineConfig.portableDetectorAudio) {
			tickBeep(client);
		}
	}

	private static void tickBeep(Minecraft client) {
		TwisterBlip nearest = null;
		double nearestDist = Double.MAX_VALUE;
		double px = client.player.getX();
		double pz = client.player.getZ();
		for (TwisterBlip blip : renderBlips) {
			double dx = blip.x() - px;
			double dz = blip.z() - pz;
			double d = Math.sqrt(dx * dx + dz * dz);
			if (d < nearestDist) {
				nearestDist = d;
				nearest = blip;
			}
		}
		if (nearest == null) {
			return;
		}
		int interval = nearestDist < 32 ? 8 : nearestDist < 64 ? 14 : nearestDist < 96 ? 22 : 32;
		long time = client.level.getGameTime();
		if (time - lastBeepGameTime < interval) {
			return;
		}
		lastBeepGameTime = time;
		float pitch = 1.15f + (float) Mth.clamp(1.0 - nearestDist / GustlineConfig.portableDetectorRadius, 0.0, 1.0) * 0.55f;
		client.level.playLocalSound(px, client.player.getY(), pz, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.35f, pitch, false);
	}

	private static void ensureTexture(Minecraft client) {
		if (texture != null) {
			return;
		}
		texture = new DynamicTexture(TEX, TEX, false);
		textureId = client.getTextureManager().register(Gustline.MOD_ID + "/portable_detector", texture);
	}

	private static void updateScreen(Minecraft client) {
		ensureTexture(client);
		long time = client.level != null ? client.level.getGameTime() : 0L;
		float yawUse = client.player != null ? client.player.getYRot() : yaw;
		double px = client.player != null ? client.player.getX() : originX;
		double pz = client.player != null ? client.player.getZ() : originZ;
		RadarDisplayPainter.paintPortable(
				pixels,
				px,
				pz,
				yawUse,
				renderBlips,
				time,
				(float) GustlineConfig.portableDetectorRadius
		);
		var nativeImage = texture.getPixels();
		if (nativeImage != null) {
			for (int i = 0; i < pixels.length; i++) {
				nativeImage.setPixelRGBA(i % TEX, i / TEX, abgr(pixels[i]));
			}
			texture.upload();
		}
	}

	private static int abgr(int argb) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;
		return (a << 24) | (b << 16) | (g << 8) | r;
	}

	/** Vanilla-map-style two-handed inspection pose while RMB raise is active. */
	public static void renderTwoHandedInspection(
			ItemInHandRenderer renderer,
			PoseStack pose,
			MultiBufferSource buffers,
			int light,
			float pitch,
			float equipProgress,
			float swingProgress,
			ItemStack stack,
			float partialTick
	) {
		Minecraft client = Minecraft.getInstance();
		updateScreen(client);
		float raise = Mth.lerp(partialTick, raiseAmountO, raiseAmount);
		float ease = raise * raise * (3f - 2f * raise);

		pose.pushPose();

		float swingSqrt = Mth.sqrt(swingProgress);
		float swingY = -0.2f * Mth.sin(swingProgress * (float) Math.PI);
		float swingZ = -0.4f * Mth.sin(swingSqrt * (float) Math.PI);
		pose.translate(0.0f, -swingY * 0.5f, swingZ);

		ItemInHandRendererAccessor access = (ItemInHandRendererAccessor) renderer;
		float mapTilt = access.gustline$invokeCalculateMapTilt(pitch);
		float mapY = 0.04f + equipProgress * -1.2f + mapTilt * -0.5f;
		float mapZ = -0.72f;

		// Blend from one-handed corner toward centered map-like hold above the hotbar.
		float tx = Mth.lerp(ease, 0.28f, 0.0f);
		float ty = Mth.lerp(ease, -0.22f, mapY + 0.12f);
		float tz = Mth.lerp(ease, -0.58f, mapZ + 0.04f);
		pose.translate(tx, ty, tz);

		// Face the camera directly at full raise (no pitch-warped perspective).
		float rotX = Mth.lerp(ease, 30f, mapTilt * -8f);
		pose.mulPose(Axis.XP.rotationDegrees(rotX));

		LocalPlayer player = client.player;
		if (player != null && !player.isInvisible() && ease > 0.25f) {
			pose.pushPose();
			pose.mulPose(Axis.YP.rotationDegrees(90.0f));
			access.gustline$invokeRenderMapHand(pose, buffers, light, HumanoidArm.RIGHT);
			access.gustline$invokeRenderMapHand(pose, buffers, light, HumanoidArm.LEFT);
			pose.popPose();
		}

		float swingRot = Mth.sin(swingSqrt * (float) Math.PI) * 20.0f * (1f - ease);
		pose.mulPose(Axis.XP.rotationDegrees(swingRot));
		float scale = Mth.lerp(ease, 0.95f, 1.55f);
		pose.scale(scale, scale, scale);

		// Orient like vanilla renderMap so the screen faces the camera flat.
		pose.mulPose(Axis.YP.rotationDegrees(180.0f));
		pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
		pose.translate(0.0f, -0.30f, 0.02f);

		renderDeviceContents(pose, buffers, light, client);
		pose.popPose();
	}

	private static void render(ItemStack stack, ItemDisplayContext mode, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		Minecraft client = Minecraft.getInstance();
		updateScreen(client);

		// First-person inspection is drawn by ItemInHandRenderer mixin to avoid duplicates.
		if ((mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || mode == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
				&& getRaiseAmount() > 0.001f) {
			return;
		}

		pose.pushPose();
		applyDisplay(pose, mode, 0f);
		renderDeviceContents(pose, buffers, light, client);
		pose.popPose();
	}

	private static void renderDeviceContents(PoseStack pose, MultiBufferSource buffers, int light, Minecraft client) {
		drawBox(pose, buffers, light, -0.32f, -0.02f, -0.08f, 0.32f, 0.58f, 0.10f, 0.18f, 0.18f, 0.20f);
		drawBox(pose, buffers, light, -0.34f, 0.05f, -0.06f, -0.28f, 0.48f, 0.08f, 0.92f, 0.42f, 0.10f);
		drawBox(pose, buffers, light, 0.28f, 0.05f, -0.06f, 0.34f, 0.48f, 0.08f, 0.92f, 0.42f, 0.10f);
		drawBox(pose, buffers, light, -0.26f, 0.58f, -0.02f, -0.22f, 0.78f, 0.02f, 0.45f, 0.45f, 0.48f);
		drawBox(pose, buffers, light, 0.20f, 0.50f, 0.105f, 0.26f, 0.56f, 0.125f, 0.2f, 0.95f, 0.35f);
		drawBox(pose, buffers, light, -0.26f, 0.06f, 0.10f, 0.26f, 0.50f, 0.112f, 0.08f, 0.10f, 0.10f);
		drawBox(pose, buffers, light, -0.24f, 0.005f, 0.105f, 0.24f, 0.07f, 0.118f, 0.04f, 0.05f, 0.05f);

		float x0 = -0.235f;
		float x1 = 0.235f;
		float y0 = 0.095f;
		float y1 = 0.475f;
		float zScreen = 0.119f;

		VertexConsumer screen = buffers.getBuffer(RenderType.entityCutoutNoCull(textureId));
		PoseStack.Pose last = pose.last();
		Matrix4f mat = last.pose();
		vertex(screen, mat, last, x0, y0, zScreen, 0f, 1f, FULL_BRIGHT);
		vertex(screen, mat, last, x1, y0, zScreen, 1f, 1f, FULL_BRIGHT);
		vertex(screen, mat, last, x1, y1, zScreen, 1f, 0f, FULL_BRIGHT);
		vertex(screen, mat, last, x0, y1, zScreen, 0f, 0f, FULL_BRIGHT);

		Font font = client.font;
		String status = "NO TORNADO";
		int color = 0xA8FFCC;
		TwisterBlip nearest = null;
		double nearestDist = Double.MAX_VALUE;
		if (client.player != null) {
			for (TwisterBlip blip : renderBlips) {
				double d = client.player.position().distanceTo(new Vec3(blip.x(), client.player.getY(), blip.z()));
				if (d < nearestDist) {
					nearestDist = d;
					nearest = blip;
				}
			}
		}
		if (nearest != null) {
			int f = Math.max(0, Math.min(5, (nearest.size() + 1) / 2));
			status = String.format("TORNADO: %dm | F%d", Math.round(nearestDist), f);
			color = 0xFF8899;
		}

		float panelWidth = 0.44f;
		float baseScale = 0.0040f;
		float fitScale = panelWidth / Math.max(1, font.width(status));
		float statusScale = Math.min(baseScale, fitScale);
		pose.pushPose();
		pose.translate(0.0f, 0.030f, 0.121f);
		pose.scale(statusScale, -statusScale, statusScale);
		float w = font.width(status);
		font.drawInBatch(status, -w * 0.5f, 0f, color | 0xFF000000, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0, FULL_BRIGHT);
		pose.popPose();
	}

	private static void applyDisplay(PoseStack pose, ItemDisplayContext mode, float raise) {
		boolean left = mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
		float side = left ? -1f : 1f;

		switch (mode) {
			case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> {
				float ease = raise * raise * (3f - 2f * raise);
				float tx = Mth.lerp(ease, 0.42f * side, 0.00f * side);
				float ty = Mth.lerp(ease, -0.18f, 0.02f);
				float tz = Mth.lerp(ease, -0.52f, -0.28f);
				float rx = Mth.lerp(ease, 28f, 2f);
				float ry = Mth.lerp(ease, -12f * side, 0f);
				float rz = Mth.lerp(ease, -4f * side, 0f);
				float sc = Mth.lerp(ease, 0.72f, 1.05f);
				pose.translate(tx, ty, tz);
				pose.mulPose(Axis.XP.rotationDegrees(rx));
				pose.mulPose(Axis.YP.rotationDegrees(ry));
				pose.mulPose(Axis.ZP.rotationDegrees(rz));
				pose.scale(sc, sc, sc);
			}
			case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
				pose.translate(0.08f * side, 0.12f, 0.04f);
				pose.mulPose(Axis.XP.rotationDegrees(70.0f));
				pose.mulPose(Axis.YP.rotationDegrees(-8f * side));
				pose.scale(0.55f, 0.55f, 0.55f);
			}
			case GUI -> {
				pose.translate(0.5f, 0.12f, 0.0f);
				pose.mulPose(Axis.XP.rotationDegrees(22.0f));
				pose.mulPose(Axis.YP.rotationDegrees(32.0f));
				pose.scale(0.88f, 0.88f, 0.88f);
			}
			case GROUND -> {
				pose.translate(0.5f, 0.1f, 0.5f);
				pose.scale(0.45f, 0.45f, 0.45f);
			}
			default -> {
				pose.translate(0.5f, 0.15f, 0.5f);
				pose.scale(0.6f, 0.6f, 0.6f);
			}
		}
	}

	private static void drawBox(PoseStack pose, MultiBufferSource buffers, int light,
								float x0, float y0, float z0, float x1, float y1, float z1,
								float r, float g, float b) {
		VertexConsumer consumer = buffers.getBuffer(RenderType.entitySolid(BODY_TEX));
		PoseStack.Pose last = pose.last();
		Matrix4f mat = last.pose();
		quad(consumer, mat, last, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, light);
		quad(consumer, mat, last, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.7f, g * 0.7f, b * 0.7f, light);
		quad(consumer, mat, last, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r * 1.05f, g * 1.05f, b * 1.05f, light);
		quad(consumer, mat, last, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.5f, g * 0.5f, b * 0.5f, light);
		quad(consumer, mat, last, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.85f, g * 0.85f, b * 0.85f, light);
		quad(consumer, mat, last, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.85f, g * 0.85f, b * 0.85f, light);
	}

	private static void quad(VertexConsumer c, Matrix4f mat, PoseStack.Pose pose,
							 float x0, float y0, float z0, float x1, float y1, float z1,
							 float x2, float y2, float z2, float x3, float y3, float z3,
							 float r, float g, float b, int light) {
		c.addVertex(mat, x0, y0, z0).setColor(r, g, b, 1f).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
		c.addVertex(mat, x1, y1, z1).setColor(r, g, b, 1f).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
		c.addVertex(mat, x2, y2, z2).setColor(r, g, b, 1f).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
		c.addVertex(mat, x3, y3, z3).setColor(r, g, b, 1f).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
	}

	private static void vertex(VertexConsumer c, Matrix4f mat, PoseStack.Pose pose, float x, float y, float z, float u, float v, int light) {
		c.addVertex(mat, x, y, z).setColor(1f, 1f, 1f, 1f).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
	}
}
