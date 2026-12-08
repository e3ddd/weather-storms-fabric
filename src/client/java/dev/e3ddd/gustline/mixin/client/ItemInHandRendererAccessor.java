package dev.e3ddd.gustline.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemInHandRenderer.class)
public interface ItemInHandRendererAccessor {
	@Invoker("renderMapHand")
	void gustline$invokeRenderMapHand(PoseStack pose, MultiBufferSource buffers, int light, HumanoidArm arm);

	@Invoker("calculateMapTilt")
	float gustline$invokeCalculateMapTilt(float pitch);
}
