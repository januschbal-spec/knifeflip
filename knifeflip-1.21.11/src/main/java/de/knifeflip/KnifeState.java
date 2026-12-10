package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Rein clientseitiger Zustand: Messer gezogen? Läuft gerade ein Flip? */
public class KnifeState {
	public static final int DRAW_TICKS = 6;
	public static final int FLIP_TICKS = 16;

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int flipLeft = 0;
	private static int variant = 0;

	/** Nur zur Darstellung (Stock mit eigenem Modell). Wird nie an den Server gesendet. */
	private static ItemStack knifeStack;

	public static ItemStack stack() {
		if (knifeStack == null) {
			knifeStack = new ItemStack(Items.STICK);
			knifeStack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("knifeflip", "knife"));
		}
		return knifeStack;
	}

	public static boolean isDrawn() {
		return drawn;
	}

	public static void setDrawn(boolean value) {
		if (drawn != value) {
			drawn = value;
			drawAge = 0;
			flipLeft = 0;
		}
	}

	public static void startFlip() {
		if (drawn && flipLeft == 0) {
			flipLeft = FLIP_TICKS;
			variant++;
		}
	}

	public static void tick() {
		if (drawn && drawAge < DRAW_TICKS) drawAge++;
		if (flipLeft > 0) flipLeft--;
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	/** Zieh-Animation + Flip, direkt vor dem Rendern des Messers auf die Matrix angewandt. */
	public static void applyAnimations(PoseStack poseStack, float partialTick, float side) {
		// Ziehen: Messer kommt von unten hoch
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		float drawEase = 1f - (float) Math.pow(1f - d, 3);
		poseStack.translate(0f, -(1f - drawEase) * 0.5f, 0f);

		if (flipLeft > 0) {
			float t = clamp01(1f - (flipLeft - partialTick) / FLIP_TICKS);
			float eased = 1f - (float) Math.pow(1f - t, 3);
			float hop = (float) Math.sin(Math.PI * t) * 0.12f;

			// Drehpunkt ungefähr an der Handposition
			float px = 0.56f * side, py = -0.52f, pz = -0.72f;
			poseStack.translate(0f, hop, 0f);
			poseStack.translate(px, py, pz);
			if (variant % 2 == 0) {
				poseStack.mulPose(Axis.XP.rotationDegrees(-360f * eased)); // Salto
			} else {
				poseStack.mulPose(Axis.ZP.rotationDegrees(360f * side * eased)); // Twirl
				poseStack.mulPose(Axis.XP.rotationDegrees(-90f * (float) Math.sin(Math.PI * t)));
			}
			poseStack.translate(-px, -py, -pz);
		}
	}
}
