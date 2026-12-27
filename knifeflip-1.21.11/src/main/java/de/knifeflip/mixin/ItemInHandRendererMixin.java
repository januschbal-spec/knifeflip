package de.knifeflip.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.knifeflip.KnifeState;
import de.knifeflip.KnifeTuning;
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

	@Unique
	private static boolean knifeflip$smallHand(InteractionHand hand, ItemStack stack) {
		return !knifeflip$rendering && hand == InteractionHand.MAIN_HAND && stack.isEmpty()
				&& !KnifeState.isDrawn() && KnifeTuning.armScale < 0.999f;
	}

	/** Leere Hand ohne Messer: die Hand ist genauso klein wie mit Messer. */
	@Inject(method = "renderArmWithItem", at = @At("HEAD"))
	private void knifeflip$smallHandStart(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (knifeflip$smallHand(hand, stack)) {
			poseStack.pushPose();
			float side = player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;
			KnifeState.applySmallHand(poseStack, side);
		}
	}

	@Inject(method = "renderArmWithItem", at = @At("RETURN"))
	private void knifeflip$smallHandEnd(AbstractClientPlayer player, float partialTick, float xRot,
			InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (knifeflip$smallHand(hand, stack)) {
			poseStack.popPose();
		}
	}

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
				// Messer in der linken Hand? Dann benutzt das Spiel für unser Zeichnen den linken Arm.
				HumanoidArm realArm = player.getMainArm();
				boolean left = KnifeTuning.leftHand;
				float side = (left ? HumanoidArm.LEFT : realArm) == HumanoidArm.RIGHT ? 1f : -1f;
				KnifeState.forceLeftArm = left;

				poseStack.pushPose();
				KnifeState.applyBase(poseStack, partialTick, side);

				// 1) die Hand – beim Halten kommt sie erst ganz am Ende VOR das Messer
				boolean holdFront = KnifeState.handHoldsKnife(partialTick);
				if (!holdFront) {
					poseStack.pushPose();
					KnifeState.applyArm(poseStack, partialTick, side);
					this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, stack, equipProgress, poseStack,
							collector, light);
					poseStack.popPose();
				}

				// 2) Spin-Ring: der große lila Bogen um die Faust (nur während des Ring-Spins)
				int ring = KnifeState.ringStage(partialTick);
				if (ring >= 0) {
					poseStack.pushPose();
					KnifeState.applyRingPose(poseStack, partialTick, side);
					this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.ringStack(ring),
							equipProgress, poseStack, collector, light);
					poseStack.popPose();
				}

				boolean hidden = KnifeState.knifeHidden(partialTick);

				// 3) Nachbilder: beim Ring-Spin ein wirbelnder Schleier, beim Wurf ein Schweif (zuerst die ältesten)
				if (KnifeState.trailEnabled()) {
					for (int i = KnifeState.GHOSTS; i >= 1; i--) {
						float ti = KnifeState.ghostTime(partialTick, i);
						if (ti < 0f) continue;
						poseStack.pushPose();
						KnifeState.applyGhostPose(poseStack, ti, side, i);
						this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.ghostStack(i - 1, side),
								equipProgress, poseStack, collector, light);
						poseStack.popPose();
					}
				}

				// 4) Schlag: langer dünner Schweif von der Faust bis zum Messer
				int band = KnifeState.bandStage(partialTick);
				if (band >= 0 && KnifeState.trailEnabled() && KnifeState.bandVisible(partialTick)) {
					poseStack.pushPose();
					KnifeState.applyBandPose(poseStack, partialTick, side);
					this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.bandStack(band),
							equipProgress, poseStack, collector, light);
					poseStack.popPose();
				}

				// 5) das Messer selbst (beim Ring-Spin unsichtbar, wie im Video)
				if (!hidden) {
					poseStack.pushPose();
					KnifeState.applySpin(poseStack, partialTick, side);
					this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, KnifeState.stack(side), equipProgress,
							poseStack, collector, light);
					poseStack.popPose();
				}

				poseStack.popPose();

				// 6) Die Hand vor dem Messer: Griff steckt in der Faust, Ring und Klinge schauen heraus
				if (holdFront) {
					poseStack.pushPose();
					KnifeState.applyFrontDepth(poseStack);
					KnifeState.applyBase(poseStack, partialTick, side);
					poseStack.pushPose();
					KnifeState.applyArm(poseStack, partialTick, side);
					this.renderArmWithItem(player, partialTick, xRot, hand, 0.0f, stack, equipProgress, poseStack,
							collector, light);
					poseStack.popPose();
					poseStack.popPose();
				}
			} finally {
				KnifeState.forceLeftArm = false;
				knifeflip$rendering = false;
			}
			ci.cancel();
		}
	}
}
