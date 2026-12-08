package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.block.RadarBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public class RadarBlockEntityRenderer implements BlockEntityRenderer<RadarBlockEntity> {
	public static final ResourceLocation ANTENNA_MODEL = Gustline.id("block/radar_antenna");
	private static final ResourceLocation LATTICE = Gustline.id("textures/block/radar_antenna.png");
	private static final ResourceLocation MOUNT = Gustline.id("textures/block/radar_mount.png");
	private static final float DEGREES_PER_TICK = 1.35f;

	public RadarBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public void render(RadarBlockEntity radar, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
		if (radar.getLevel() == null) {
			return;
		}
		float angle = (radar.getLevel().getGameTime() + partialTick) * DEGREES_PER_TICK;

		poseStack.pushPose();
		poseStack.translate(0.5, 0.0, 0.5);
		poseStack.mulPose(Axis.YP.rotationDegrees(-angle));
		poseStack.translate(-0.5, 0.0, -0.5);

		PoseStack.Pose pose = poseStack.last();
		Matrix4f matrix = pose.pose();
		int light = packedLight;

		VertexConsumer mount = buffer.getBuffer(RenderType.entityCutoutNoCull(MOUNT));
		cube(mount, pose, matrix, 6.5f, 11.5f, 6.5f, 9.5f, 13.5f, 9.5f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		cube(mount, pose, matrix, 10.0f, 11.8f, 7.2f, 11.2f, 14.2f, 8.8f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		// Y-bracket arms (tilted with panel via shared X rotation around mount)
		poseStack.pushPose();
		poseStack.translate(0.5, 13.5 / 16.0, 0.5);
		poseStack.mulPose(Axis.XP.rotationDegrees(-22.5f));
		poseStack.translate(-0.5, -13.5 / 16.0, -0.5);
		PoseStack.Pose tiltPose = poseStack.last();
		Matrix4f tilt = tiltPose.pose();
		cube(mount, tiltPose, tilt, 5.5f, 12.5f, 7.0f, 7.0f, 16.5f, 8.2f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		cube(mount, tiltPose, tilt, 9.0f, 12.5f, 7.0f, 10.5f, 16.5f, 8.2f, 0.0f, 0.0f, 1.0f, 1.0f, light);

		VertexConsumer lattice = buffer.getBuffer(RenderType.entityCutoutNoCull(LATTICE));
		// Center panel + angled outer wings as thin lattice sheets
		cube(lattice, tiltPose, tilt, 3.5f, 12.0f, 7.55f, 12.5f, 19.5f, 8.45f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		cube(lattice, tiltPose, tilt, -2.0f, 12.5f, 6.2f, 3.5f, 19.0f, 7.0f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		cube(lattice, tiltPose, tilt, 12.5f, 12.5f, 6.2f, 18.0f, 19.0f, 7.0f, 0.0f, 0.0f, 1.0f, 1.0f, light);
		poseStack.popPose();

		poseStack.popPose();
	}

	private static void cube(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x0, float y0, float z0, float x1, float y1, float z1,
							 float u0, float v0, float u1, float v1, int light) {
		float sx0 = x0 / 16.0f;
		float sy0 = y0 / 16.0f;
		float sz0 = z0 / 16.0f;
		float sx1 = x1 / 16.0f;
		float sy1 = y1 / 16.0f;
		float sz1 = z1 / 16.0f;
		quad(consumer, pose, matrix, sx0, sy0, sz1, sx1, sy0, sz1, sx1, sy1, sz1, sx0, sy1, sz1, u0, v0, u1, v1, light, 0, 0, 1);
		quad(consumer, pose, matrix, sx1, sy0, sz0, sx0, sy0, sz0, sx0, sy1, sz0, sx1, sy1, sz0, u0, v0, u1, v1, light, 0, 0, -1);
		quad(consumer, pose, matrix, sx0, sy1, sz0, sx0, sy1, sz1, sx1, sy1, sz1, sx1, sy1, sz0, u0, v0, u1, v1, light, 0, 1, 0);
		quad(consumer, pose, matrix, sx0, sy0, sz1, sx0, sy0, sz0, sx1, sy0, sz0, sx1, sy0, sz1, u0, v0, u1, v1, light, 0, -1, 0);
		quad(consumer, pose, matrix, sx0, sy0, sz0, sx0, sy0, sz1, sx0, sy1, sz1, sx0, sy1, sz0, u0, v0, u1, v1, light, -1, 0, 0);
		quad(consumer, pose, matrix, sx1, sy0, sz1, sx1, sy0, sz0, sx1, sy1, sz0, sx1, sy1, sz1, u0, v0, u1, v1, light, 1, 0, 0);
	}

	private static void quad(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x0, float y0, float z0, float x1, float y1, float z1,
							 float x2, float y2, float z2, float x3, float y3, float z3,
							 float u0, float v0, float u1, float v1, int light, float nx, float ny, float nz) {
		vert(consumer, pose, matrix, x0, y0, z0, u0, v1, light, nx, ny, nz);
		vert(consumer, pose, matrix, x1, y1, z1, u1, v1, light, nx, ny, nz);
		vert(consumer, pose, matrix, x2, y2, z2, u1, v0, light, nx, ny, nz);
		vert(consumer, pose, matrix, x3, y3, z3, u0, v0, light, nx, ny, nz);
	}

	private static void vert(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix,
							 float x, float y, float z, float u, float v, int light, float nx, float ny, float nz) {
		consumer.addVertex(matrix, x, y, z)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
