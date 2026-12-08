package net.minecraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.e3ddd.gustline.client.ClientPortableDetector;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemInHandRenderer.class)
public class GustlineItemInHandRendererMixin {
	@Inject(method = "evaluateWhichHandsToRender", at = @At("HEAD"), cancellable = true)
	private static void gustline$hideOffhandDuringInspection(
			LocalPlayer player,
			CallbackInfoReturnable<ItemInHandRenderer.HandRenderSelection> cir
	) {
		InteractionHand hand = ClientPortableDetector.getInspectionHand(player);
		if (hand != null && ClientPortableDetector.getRaiseAmount() > 0.12f) {
			cir.setReturnValue(ItemInHandRenderer.HandRenderSelection.onlyForHand(hand));
		}
	}

	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	private void gustline$renderTwoHandedDetector(
			AbstractClientPlayer player,
			float partialTick,
			float pitch,
			InteractionHand hand,
			float swingProgress,
			ItemStack stack,
			float equipProgress,
			PoseStack pose,
			MultiBufferSource buffers,
			int light,
			CallbackInfo ci
	) {
		if (!ClientPortableDetector.shouldRenderTwoHanded(player, hand, stack)) {
			return;
		}
		ClientPortableDetector.renderTwoHandedInspection(
				(ItemInHandRenderer) (Object) this,
				pose,
				buffers,
				light,
				pitch,
				equipProgress,
				swingProgress,
				stack,
				partialTick
		);
		ci.cancel();
	}
}
