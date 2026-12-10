package de.knifeflip.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.knifeflip.KnifeState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {

	@Shadow
	protected abstract void renderArmWithItem(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light);

	/**
	 * Leere Haupthand + Messer gezogen: statt der leeren Hand wird das (rein optische) Messer gerendert.
	 * Der Server bekommt davon nichts mit.
	 */
	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	private void knifeflip$renderKnife(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (hand == InteractionHand.MAIN_HAND && stack.isEmpty() && KnifeState.isDrawn()) {
			poseStack.pushPose();
			float side = player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;
			KnifeState.applyAnimations(poseStack, partialTick, side);
			this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.stack(), equipProgress,
					poseStack, collector, light);
			poseStack.popPose();
			ci.cancel();
		}
	}
}
