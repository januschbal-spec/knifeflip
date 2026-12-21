package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Rein clientseitiger Zustand: Karambit gezogen? Läuft gerade ein Flip? */
public class KnifeState {
	// ===== Hier kannst du Position und Größe einstellen =====
	/** Hand + Messer Richtung Bildschirmmitte (größer = weiter nach links, bei Rechtshändern). */
	private static final float BASE_X = 0.30f;
	/** Hand + Messer nach oben (negativ = nach unten). */
	private static final float BASE_Y = 0.14f;
	/** Hand + Messer zur Kamera (positiv = näher). */
	private static final float BASE_Z = 0.06f;
	/** Gesamtgröße von Hand + Messer. */
	private static final float BASE_SCALE = 1.25f;
	/** Verschiebung des Messers relativ zur Hand (falls es nicht genau in der Faust sitzt). */
	private static final float KNIFE_DX = 0.0f, KNIFE_DY = 0.0f, KNIFE_DZ = 0.0f;
	/** Wie weit das Messer beim Flip seitlich ausschlägt. */
	private static final float SWEEP = 0.34f;
	/** Wie stark sich der Arm beim Flip mitbewegt. */
	private static final float ARM_SWAY = 0.07f;
	// =======================================================

	public static final int DRAW_TICKS = 10;
	/** Dauer eines Flips in Ticks (20 Ticks = 1 Sekunde). Kleiner = schneller. */
	public static final int FLIP_TICKS = 9;

	private static final float PX = 0.56f, PY = -0.52f, PZ = -0.72f; // Drehpunkt (Handposition)

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static int flipDir = -1;   // laufender Flip: -1 links, +1 rechts
	private static int nextDir = -1;   // nächster Flip (wechselt jedes Mal)
	private static long flipStartNanos = 0L;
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

	/** Startet den nächsten Flip (links, rechts, links, ...). Gibt true zurück, wenn einer gestartet wurde. */
	public static boolean startFlip() {
		if (drawn && trickLeft == 0) {
			flipDir = nextDir;
			nextDir = -nextDir;
			trickLeft = FLIP_TICKS;
			flipStartNanos = System.nanoTime();
			return true;
		}
		return false;
	}

	public static void tick() {
		if (drawn && drawAge < DRAW_TICKS) drawAge++;
		if (drawn) idleAge++;
		if (trickLeft > 0) trickLeft--;
	}

	// ----- Infos für den Schweif (Bildschirm-Linien) -----

	public static boolean isFlipping() {
		return drawn && trickLeft > 0;
	}

	public static int flipDirection() {
		return flipDir;
	}

	/** Seitliche Position des Messers während des Flips: -1 (ganz links) .. +1 (ganz rechts). */
	public static float lateralOffset() {
		if (!isFlipping()) return 0f;
		float ms = (System.nanoTime() - flipStartNanos) / 1_000_000f;
		float t = clamp01(ms / (FLIP_TICKS * 50f));
		return flipDir * (float) Math.sin(Math.PI * t);
	}

	/** Wird von KnifeStreaks aus Kompatibilitätsgründen weiter angeboten, ist aber nicht mehr nötig. */
	public static float[] streakState() {
		return new float[] {-1f, -1f};
	}

	// ----- Hilfen -----

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	private static float easeOut(float u) {
		return 1f - (float) Math.pow(1f - u, 3);
	}

	private static float trickProgress(float partialTick) {
		if (trickLeft == 0) return -1f;
		return clamp01(1f - (trickLeft - partialTick) / FLIP_TICKS);
	}

	// ----- Animation -----

	/**
	 * Gilt für Hand UND Messer: Position, Größe, Hochkommen beim Ziehen und
	 * leichtes Mitbewegen des Arms in Flip-Richtung.
	 */
	public static void applyBase(PoseStack ps, float partialTick, float side) {
		final float px = PX * side;

		// näher zur Mitte, höher und größer
		ps.translate(BASE_X * side, BASE_Y, BASE_Z);
		ps.translate(px, PY, PZ);
		ps.scale(BASE_SCALE, BASE_SCALE, BASE_SCALE);
		ps.translate(-px, -PY, -PZ);

		// Ziehen: Hand mit Messer kommt von unten hoch
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		ps.translate(0f, -(1f - easeOut(d)) * 0.6f, 0f);

		// Arm bewegt sich leicht mit dem Flip mit
		float t = trickProgress(partialTick);
		if (t >= 0f) {
			float arc = (float) Math.sin(Math.PI * t);
			ps.translate(flipDir * ARM_SWAY * arc, 0.03f * arc, 0.05f * arc);
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.ZP.rotationDegrees(-flipDir * 7f * arc));
			ps.mulPose(Axis.YP.rotationDegrees(flipDir * 5f * arc));
			ps.translate(-px, -PY, -PZ);
		}
	}

	/** Nur fürs Messer: Flip nach links/rechts (die Hand bewegt sich nur leicht mit). */
	public static void applySpin(PoseStack ps, float partialTick, float side) {
		final float px = PX * side;
		ps.translate(KNIFE_DX * side, KNIFE_DY, KNIFE_DZ);

		// Ziehen: Messer wird hochgeschnippt und dreht sich fast einmal in die Hand
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		if (d < 1f) {
			float de = easeOut(d);
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.XP.rotationDegrees(-320f * (1f - de) * (1f - de)));
			ps.mulPose(Axis.ZP.rotationDegrees(25f * side * (1f - de)));
			ps.translate(-px, -PY, -PZ);
		}

		float t = trickProgress(partialTick);
		ps.translate(px, PY, PZ);
		if (t < 0f) {
			// Idle: leichtes Wippen
			float a = idleAge + partialTick;
			ps.mulPose(Axis.ZP.rotationDegrees(3.0f * side * (float) Math.sin(a * 0.13f)));
			ps.mulPose(Axis.XP.rotationDegrees(2.0f * (float) Math.sin(a * 0.09f + 1f)));
		} else {
			flip(ps, flipDir, t);
		}
		ps.translate(-px, -PY, -PZ);
	}

	/** Ein Flip zur Seite: dir = -1 links, +1 rechts, t = 0..1. */
	private static void flip(PoseStack ps, int dir, float t) {
		float e = 1f - (float) Math.pow(1f - t, 3); // schnell raus, weich aus
		float arc = (float) Math.sin(Math.PI * t);
		ps.translate(dir * SWEEP * arc, 0.09f * arc, 0.04f * arc);
		ps.mulPose(Axis.YP.rotationDegrees(dir * 26f * arc));
		ps.mulPose(Axis.XP.rotationDegrees(-10f * arc));
		ps.mulPose(Axis.ZP.rotationDegrees(-dir * 360f * e)); // Überschlag zur Seite
	}
}
