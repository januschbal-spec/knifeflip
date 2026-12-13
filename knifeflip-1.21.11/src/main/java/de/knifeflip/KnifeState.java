package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Rein clientseitiger Zustand: Karambit gezogen? Läuft gerade ein Flip? */
public class KnifeState {
	public static final int DRAW_TICKS = 8;
	/** Dauer eines einzelnen Flips in Ticks (20 Ticks = 1 Sekunde). Kleiner = schneller. */
	public static final int FLIP_TICKS = 8;

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static int flipDir = -1;       // Richtung des laufenden Flips: -1 links, +1 rechts
	private static int nextDir = -1;       // Richtung des nächsten Flips (wechselt jedes Mal)
	private static long trickStartNanos = 0L;
	private static boolean autoFlip = false; // Dauer-Flip an/aus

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
			idleAge = 0;
			trickLeft = 0;
			nextDir = -1; // erster Flip geht immer nach links
			autoFlip = false; // Messer weg (z. B. Item in der Hotbar gewählt) = Dauer-Flip aus
		}
	}

	public static boolean isAutoFlip() {
		return autoFlip;
	}

	/** Dauer-Flip ein-/ausschalten (nur bei gezogenem Messer). */
	public static void toggleAutoFlip() {
		if (drawn) autoFlip = !autoFlip;
	}

	/**
	 * Startet den nächsten Flip (links, rechts, links, rechts, ...), falls nicht gerade einer läuft.
	 * Gibt true zurück, wenn ein neuer Flip gestartet wurde.
	 */
	public static boolean startFlip() {
		if (drawn && trickLeft == 0) {
			flipDir = nextDir;
			nextDir = -nextDir;
			trickLeft = FLIP_TICKS;
			trickStartNanos = System.nanoTime();
			return true;
		}
		return false;
	}

	public static void tick() {
		if (drawn && drawAge < DRAW_TICKS) drawAge++;
		if (drawn) idleAge++;
		if (trickLeft > 0) trickLeft--;
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	/**
	 * Fortschritt der Streifen links/rechts (0..1), oder -1, wenn dort gerade nichts läuft.
	 * Rückgabe: {links, rechts}
	 */
	public static float[] streakState() {
		float left = -1f, right = -1f;
		if (drawn && trickLeft > 0) {
			float ms = (System.nanoTime() - trickStartNanos) / 1_000_000f;
			float t = clamp01(ms / (FLIP_TICKS * 50f));
			if (flipDir < 0) left = t; else right = t;
		}
		return new float[] {left, right};
	}

	/** Ein Flip zur Seite: dir = -1 links, +1 rechts, t = 0..1. */
	private static void flip(PoseStack ps, int dir, float t) {
		float e = 1f - (float) Math.pow(1f - t, 3); // schnell raus, weich aus
		float arc = (float) Math.sin(Math.PI * t);
		ps.translate(dir * 0.30f * arc, 0.09f * arc, 0.04f * arc);
		ps.mulPose(Axis.YP.rotationDegrees(dir * 26f * arc));
		ps.mulPose(Axis.XP.rotationDegrees(-10f * arc));
		ps.mulPose(Axis.ZP.rotationDegrees(-dir * 360f * e)); // Überschlag zur Seite
	}

	/** Ziehen, leichtes Wippen und Flips – direkt vor dem Rendern des Messers auf die Matrix angewandt. */
	public static void applyAnimations(PoseStack poseStack, float partialTick, float side) {
		// Drehpunkt ungefähr an der Handposition
		final float px = 0.56f * side, py = -0.52f, pz = -0.72f;

		// 1) Ziehen: Messer schnellt von unten hoch und kippt in Position
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		float de = 1f - (float) Math.pow(1f - d, 3);
		poseStack.translate(0f, -(1f - de) * 0.55f, 0f);
		if (d < 1f) {
			poseStack.translate(px, py, pz);
			poseStack.mulPose(Axis.XP.rotationDegrees(-70f * (1f - de)));
			poseStack.mulPose(Axis.ZP.rotationDegrees(40f * side * (1f - de)));
			poseStack.translate(-px, -py, -pz);
		}

		if (trickLeft == 0) {
			// 2) Idle: ganz leichtes Wippen
			float a = idleAge + partialTick;
			poseStack.translate(px, py, pz);
			poseStack.mulPose(Axis.ZP.rotationDegrees(3.0f * side * (float) Math.sin(a * 0.13f)));
			poseStack.mulPose(Axis.XP.rotationDegrees(2.0f * (float) Math.sin(a * 0.09f + 1f)));
			poseStack.translate(-px, -py, -pz);
			return;
		}

		// 3) Flip nach links bzw. rechts
		float t = clamp01(1f - (trickLeft - partialTick) / FLIP_TICKS);
		poseStack.translate(px, py, pz);
		flip(poseStack, flipDir, t);
		poseStack.translate(-px, -py, -pz);
	}
}
