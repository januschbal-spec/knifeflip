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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {

	@Unique
	private static boolean knifeflip$rendering = false;

	@Shadow
	protected abstract void renderArmWithItem(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light);

	/**
	 * Leere Haupthand + Messer gezogen: Wir zeichnen die Hand (wie im Original bei leerer Hand)
	 * und das rein optische Karambit darin. Nur das Messer dreht sich um den Finger.
	 * Der Server bekommt davon nichts mit.
	 */
	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	private void knifeflip$renderKnife(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (knifeflip$rendering) return;
		if (hand == InteractionHand.MAIN_HAND && stack.isEmpty() && KnifeState.isDrawn()) {
			knifeflip$rendering = true;
			try {
				float side = player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;

				poseStack.pushPose();
				KnifeState.applyBase(poseStack, partialTick, side);

				// 1) die Hand
				this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, stack, equipProgress, poseStack,
						collector, light);

				// 2) das Messer – nur das dreht sich um den Finger
				poseStack.pushPose();
				KnifeState.applySpin(poseStack, partialTick, side);
				this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.stack(), equipProgress,
						poseStack, collector, light);
				poseStack.popPose();

				// 3) leuchtender Schweif hinter der Klinge
				KnifeState.submitTrail(collector, poseStack, partialTick, side);

				poseStack.popPose();
			} finally {
				knifeflip$rendering = false;
			}
			ci.cancel();
		}
	}
}
