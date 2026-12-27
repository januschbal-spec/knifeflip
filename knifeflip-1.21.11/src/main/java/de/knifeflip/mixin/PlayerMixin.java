package de.knifeflip.mixin;

import de.knifeflip.KnifeState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nur kurz beim Zeichnen des Messers: Das Spiel soll den linken Arm als Haupt-Arm benutzen. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "getMainArm", at = @At("HEAD"), cancellable = true)
	private void knifeflip$forceLeftArm(CallbackInfoReturnable<HumanoidArm> cir) {
		if (KnifeState.forceLeftArm) {
			cir.setReturnValue(HumanoidArm.LEFT);
		}
	}
}
