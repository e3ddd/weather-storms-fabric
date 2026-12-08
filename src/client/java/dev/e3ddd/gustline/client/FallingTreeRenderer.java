package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.entity.FallingTreeEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

public class FallingTreeRenderer extends EntityRenderer<FallingTreeEntity> {
	private final BlockRenderDispatcher blocks;

	public FallingTreeRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.blocks = context.getBlockRenderDispatcher();
		this.shadowRadius = 0.0f;
	}

	@Override
	public void render(FallingTreeEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		float progress = entity.fallProgress(partialTick);
		float angle = progress * 90.0f;
		Direction dir = entity.fallDirection();

		poseStack.pushPose();
		// Pivot at trunk base; rotate rigidly with wind direction.
		switch (dir) {
			case WEST -> poseStack.mulPose(Axis.ZP.rotationDegrees(angle));
			case SOUTH -> poseStack.mulPose(Axis.XP.rotationDegrees(angle));
			case NORTH -> poseStack.mulPose(Axis.XP.rotationDegrees(-angle));
			default -> poseStack.mulPose(Axis.ZP.rotationDegrees(-angle)); // EAST
		}

		int light = packedLight;
		for (FallingTreeEntity.TreeBlock part : entity.clientBlocks()) {
			poseStack.pushPose();
			poseStack.translate(part.dx(), part.dy(), part.dz());
			BlockState state = part.state();
			this.blocks.renderSingleBlock(state, poseStack, buffer, light, OverlayTexture.NO_OVERLAY);
			poseStack.popPose();
		}
		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
	}

	@Override
	public ResourceLocation getTextureLocation(FallingTreeEntity entity) {
		return ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	}
}
