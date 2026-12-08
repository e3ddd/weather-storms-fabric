package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class SirenBlockEntityRenderer implements BlockEntityRenderer<SirenBlockEntity> {
	private static final ResourceLocation TEXTURE = Gustline.id("textures/block/tornado_siren_head.png");

	public SirenBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public boolean shouldRenderOffScreen(SirenBlockEntity siren) {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}

	@Override
	public void render(SirenBlockEntity siren, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
		SirenSoundManager.update(siren);

		float flash = siren.flashBrightness(partialTick);
		int light = packedLight;
		if (flash > 0.4f) {
			light = Math.max(packedLight, 0x00F000F0);
		}

		int metalR = 210, metalG = 212, metalB = 218;
		int metalDkR = 150, metalDkG = 152, metalDkB = 158;
		int recessR = 28, recessG = 28, recessB = 32;
		int lampR = siren.isAlarming() ? 255 : 120;
		int lampG = siren.isAlarming() ? 40 + Mth.floor(flash * 50) : 28;
		int lampB = siren.isAlarming() ? 32 : 30;
		if (siren.isAlarming()) {
			lampR = 220 + Mth.floor(flash * 35);
		}

		poseStack.pushPose();
		poseStack.translate(0.5, 0.0, 0.5);
		poseStack.mulPose(Axis.YP.rotationDegrees(-siren.headAngle(partialTick)));
		poseStack.translate(-0.5, 0.0, -0.5);

		VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		PoseStack.Pose pose = poseStack.last();
		Matrix4f matrix = pose.pose();

		// UV regions in 32x32 atlas (normalized)
		float uMetal0 = 0.0f, uMetal1 = 0.5f, vMetal0 = 0.0f, vMetal1 = 0.5f;
		float uHorn0 = 0.5f, uHorn1 = 1.0f, vHorn0 = 0.0f, vHorn1 = 0.5f;
		float uRec0 = 0.0f, uRec1 = 0.5f, vRec0 = 0.5f, vRec1 = 1.0f;
		float uLamp0 = 0.5f, uLamp1 = 1.0f, vLamp0 = 0.5f, vLamp1 = 1.0f;

		// Head sits on stand mount hub (y≈15.25); rotating parts start above the static stand
		cube(consumer, pose, matrix, 4.4f, 15.3f, 4.4f, 11.6f, 20.2f, 11.6f, uMetal0, vMetal0, uMetal1, vMetal1, metalR, metalG, metalB, light);
		cube(consumer, pose, matrix, 5.0f, 15.8f, 7.8f, 11.0f, 20.6f, 12.6f, uMetal0, vMetal0, uMetal1, vMetal1, metalDkR, metalDkG, metalDkB, light);

		cube(consumer, pose, matrix, 5.6f, 16.0f, 4.2f, 10.4f, 20.2f, 8.0f, uHorn0, vHorn0, uHorn1, vHorn1, metalR, metalG, metalB, light);
		cube(consumer, pose, matrix, 4.4f, 15.6f, 1.4f, 11.6f, 20.6f, 4.6f, uHorn0, vHorn0, uHorn1, vHorn1, metalR, metalG, metalB, light);
		cube(consumer, pose, matrix, 3.0f, 15.0f, -1.6f, 13.0f, 21.2f, 1.8f, uHorn0, vHorn0, uHorn1, vHorn1, metalR - 10, metalG - 10, metalB - 8, light);
		cube(consumer, pose, matrix, 2.2f, 14.6f, -2.4f, 13.8f, 21.6f, -1.2f, uHorn0, vHorn0, uHorn1, vHorn1, metalDkR, metalDkG, metalDkB, light);

		cube(consumer, pose, matrix, 4.0f, 15.4f, -2.0f, 12.0f, 20.8f, -0.2f, uRec0, vRec0, uRec1, vRec1, recessR, recessG, recessB, light);
		cube(consumer, pose, matrix, 6.4f, 16.6f, -1.4f, 9.6f, 19.6f, 0.8f, uMetal0, vMetal0, uMetal1, vMetal1, metalR, metalG, metalB, light);
		cube(consumer, pose, matrix, 7.0f, 17.0f, -1.8f, 9.0f, 19.0f, -0.6f, uRec0, vRec0, uRec1, vRec1, recessR + 10, recessG + 10, recessB + 12, light);

		cube(consumer, pose, matrix, 5.0f, 15.4f, 0.2f, 5.8f, 16.2f, 8.2f, uMetal0, vMetal0, uMetal1, vMetal1, metalDkR, metalDkG, metalDkB, light);
		cube(consumer, pose, matrix, 10.2f, 15.4f, 0.2f, 11.0f, 16.2f, 8.2f, uMetal0, vMetal0, uMetal1, vMetal1, metalDkR, metalDkG, metalDkB, light);

		cube(consumer, pose, matrix, 6.8f, 20.6f, 8.8f, 9.2f, 22.0f, 11.2f, uLamp0, vLamp0, uLamp1, vLamp1, lampR, lampG, lampB, light);
		cube(consumer, pose, matrix, 7.2f, 22.0f, 9.2f, 8.8f, 22.6f, 10.8f, uLamp0, vLamp0, uLamp1, vLamp1, lampR, Math.min(255, lampG + 20), lampB, light);

		poseStack.popPose();
	}

	private static void cube(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x0, float y0, float z0, float x1, float y1, float z1,
							 float u0, float v0, float u1, float v1,
							 int r, int g, int b, int light) {
		float sx0 = x0 / 16.0f;
		float sy0 = y0 / 16.0f;
		float sz0 = z0 / 16.0f;
		float sx1 = x1 / 16.0f;
		float sy1 = y1 / 16.0f;
		float sz1 = z1 / 16.0f;
		quad(consumer, pose, matrix, sx0, sy0, sz1, sx1, sy0, sz1, sx1, sy1, sz1, sx0, sy1, sz1, u0, v0, u1, v1, r, g, b, light, 0, 0, 1);
		quad(consumer, pose, matrix, sx1, sy0, sz0, sx0, sy0, sz0, sx0, sy1, sz0, sx1, sy1, sz0, u0, v0, u1, v1, r, g, b, light, 0, 0, -1);
		quad(consumer, pose, matrix, sx0, sy1, sz0, sx0, sy1, sz1, sx1, sy1, sz1, sx1, sy1, sz0, u0, v0, u1, v1, r, g, b, light, 0, 1, 0);
		quad(consumer, pose, matrix, sx0, sy0, sz1, sx0, sy0, sz0, sx1, sy0, sz0, sx1, sy0, sz1, u0, v0, u1, v1, r, g, b, light, 0, -1, 0);
		quad(consumer, pose, matrix, sx0, sy0, sz0, sx0, sy0, sz1, sx0, sy1, sz1, sx0, sy1, sz0, u0, v0, u1, v1, r, g, b, light, -1, 0, 0);
		quad(consumer, pose, matrix, sx1, sy0, sz1, sx1, sy0, sz0, sx1, sy1, sz0, sx1, sy1, sz1, u0, v0, u1, v1, r, g, b, light, 1, 0, 0);
	}

	private static void quad(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x0, float y0, float z0, float x1, float y1, float z1,
							 float x2, float y2, float z2, float x3, float y3, float z3,
							 float u0, float v0, float u1, float v1,
							 int r, int g, int b, int light, float nx, float ny, float nz) {
		vert(consumer, pose, matrix, x0, y0, z0, u0, v1, r, g, b, light, nx, ny, nz);
		vert(consumer, pose, matrix, x1, y1, z1, u1, v1, r, g, b, light, nx, ny, nz);
		vert(consumer, pose, matrix, x2, y2, z2, u1, v0, r, g, b, light, nx, ny, nz);
		vert(consumer, pose, matrix, x3, y3, z3, u0, v0, r, g, b, light, nx, ny, nz);
	}

	private static void vert(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x, float y, float z, float u, float v,
							 int r, int g, int b, int light, float nx, float ny, float nz) {
		consumer.addVertex(matrix, x, y, z)
				.setColor(r, g, b, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
