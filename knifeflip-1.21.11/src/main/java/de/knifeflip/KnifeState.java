package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Rein clientseitiger Zustand: Karambit gezogen? Läuft gerade der Trick?
 * Ablauf eines Tricks (wie im Vorbild-Video): schneller Ring-Spin um den Finger,
 * dann hochwerfen mit Überschlägen, fangen, kurz ausfedern.
 */
public class KnifeState {
	// ===== Hier kannst du Position, Größe und Tempo einstellen =====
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
	/** Dauer eines ganzen Tricks in Ticks (20 Ticks = 1 Sekunde). Kleiner = schneller. */
	public static final int CYCLE_TICKS = 76;
	/** Anzahl Umdrehungen beim Ring-Spin. */
	private static final float SPIN_TURNS = 6f;
	/** Wurfhöhe (in Blöcken). */
	private static final float TOSS_HEIGHT = 0.55f;
	/** Neigung der Spin-Ebene in Grad (macht aus dem Kreis eine Ellipse wie im Video). */
	private static final float TILT = 38f;
	// ================================================================

	public static final int DRAW_TICKS = 10;

	/** Anteile des Tricks: Spin bis 0.48, Wurf bis 0.84, dann Fangen und Ausfedern. */
	private static final float PHASE_SPIN = 0.48f, PHASE_TOSS = 0.84f;

	private static final float PX = 0.56f, PY = -0.52f, PZ = -0.72f; // Handposition (Item-Ursprung)

	// Punkte am Messer (Modelleinheiten relativ zum Ring) und Umrechnung in Blöcke
	private static final float MODEL_UNIT = 0.9f / 16f; // Display-Skalierung / 16
	private static final float[] BLADE_MID = {-7.49f, -2.32f};
	private static final float[] BLADE_TIP = {-10.25f, -0.07f};

	private static final int PINK = 0xFF4FD8, PURPLE = 0x9B4DFF;

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static boolean autoFlip = false; // Dauer-Trick an/aus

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
			autoFlip = false; // Messer weg (z. B. Item in der Hotbar gewählt) = Dauer-Trick aus
		}
	}

	public static boolean isAutoFlip() {
		return autoFlip;
	}

	/** Dauer-Trick ein-/ausschalten (nur bei gezogenem Messer). */
	public static void toggleAutoFlip() {
		if (drawn) autoFlip = !autoFlip;
	}

	/** Startet den nächsten Trick, falls nicht gerade einer läuft. Gibt true zurück, wenn einer gestartet wurde. */
	public static boolean startFlip() {
		if (drawn && trickLeft == 0 && drawAge >= DRAW_TICKS) {
			trickLeft = CYCLE_TICKS;
			return true;
		}
		return false;
	}

	public static void tick() {
		if (drawn && drawAge < DRAW_TICKS) drawAge++;
		if (drawn) idleAge++;
		if (trickLeft > 0) trickLeft--;
	}

	// ----- Hilfen -----

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	private static float easeOut(float u) {
		return 1f - (float) Math.pow(1f - u, 3);
	}

	private static float easeInOut(float u) {
		return u < 0.5f ? 4f * u * u * u : 1f - (float) Math.pow(-2f * u + 2f, 3) / 2f;
	}

	/** Fortschritt des Tricks (0..1) oder -1, wenn keiner läuft. */
	private static float cycleProgress(float partialTick) {
		if (trickLeft == 0) return -1f;
		return clamp01(1f - (trickLeft - partialTick) / CYCLE_TICKS);
	}

	// ----- Animation -----

	/** Gilt für Hand UND Messer: Position, Größe, Hochkommen beim Ziehen, kleines Mitfedern beim Fangen. */
	public static void applyBase(PoseStack ps, float partialTick, float side) {
		final float px = PX * side;

		ps.translate(BASE_X * side, BASE_Y, BASE_Z);
		ps.translate(px, PY, PZ);
		ps.scale(BASE_SCALE, BASE_SCALE, BASE_SCALE);
		ps.translate(-px, -PY, -PZ);

		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		ps.translate(0f, -(1f - easeOut(d)) * 0.6f, 0f);

		float t = cycleProgress(partialTick);
		if (t >= PHASE_TOSS) {
			// Die Hand federt kurz mit, wenn das Messer gefangen wird
			float w = (t - PHASE_TOSS) / (1f - PHASE_TOSS);
			ps.translate(0f, 0.035f * (float) (Math.exp(-5.0 * w) * Math.sin(11.0 * w)), 0f);
		} else if (t >= PHASE_SPIN) {
			// Kleiner Ruck der Hand beim Abwurf
			float v = (t - PHASE_SPIN) / (PHASE_TOSS - PHASE_SPIN);
			ps.translate(0f, 0.03f * (float) Math.sin(Math.PI * Math.min(1f, v * 4f)), 0f);
		}
	}

	/** Nur fürs Messer: Ziehen, Idle-Wippen oder der Trick (Hand bleibt dabei ruhig). */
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

		float t = cycleProgress(partialTick);
		if (t < 0f) {
			float a = idleAge + partialTick;
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.ZP.rotationDegrees(3.0f * side * (float) Math.sin(a * 0.13f)));
			ps.mulPose(Axis.XP.rotationDegrees(2.0f * (float) Math.sin(a * 0.09f + 1f)));
			ps.translate(-px, -PY, -PZ);
		} else {
			spinPose(ps, t, side);
		}
	}

	/** Position/Drehung des Messers zum Tricks-Zeitpunkt t (0..1). Wird auch für den Schweif benutzt. */
	private static void spinPose(PoseStack ps, float t, float side) {
		final float px = PX * side;
		float roll = 0f, dx = 0f, dy = 0f, dz = 0f;

		if (t < PHASE_SPIN) {
			// 1) Ring-Spin: schnell um den Finger, mit weichem Anlauf und Auslauf
			float u = t / PHASE_SPIN;
			roll = -360f * SPIN_TURNS * easeInOut(u);
		} else if (t < PHASE_TOSS) {
			// 2) Wurf: Messer fliegt hoch, überschlägt sich und kommt zurück
			float v = (t - PHASE_SPIN) / (PHASE_TOSS - PHASE_SPIN);
			float arc = 4f * v * (1f - v);
			dy = TOSS_HEIGHT * arc;
			dx = -0.10f * side * (float) Math.sin(Math.PI * v);
			dz = 0.06f * arc;
			roll = -720f * v;
		} else {
			// 3) Fangen: kurz ausfedern
			float w = (t - PHASE_TOSS) / (1f - PHASE_TOSS);
			roll = 16f * (float) (Math.exp(-4.5 * w) * Math.cos(13.0 * w));
			dy = -0.035f * (float) (Math.exp(-5.0 * w) * Math.sin(13.0 * w));
		}

		ps.translate(px, PY, PZ);
		ps.translate(dx, dy, dz);
		ps.mulPose(Axis.YP.rotationDegrees(TILT * side));
		ps.mulPose(Axis.ZP.rotationDegrees(roll));
		ps.mulPose(Axis.YP.rotationDegrees(-TILT * side));
		ps.translate(-px, -PY, -PZ);
	}

	// ----- Schweif (leuchtende Bänder hinter der Klinge) -----

	private static int argb(float alpha, int rgb) {
		int a = Math.max(0, Math.min(255, (int) (alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	private static int mix(float f) { // f = 0: Pink (frisch) .. 1: Lila (alt)
		int r = (int) (((PINK >> 16) & 255) * (1f - f) + ((PURPLE >> 16) & 255) * f);
		int g = (int) (((PINK >> 8) & 255) * (1f - f) + ((PURPLE >> 8) & 255) * f);
		int b = (int) ((PINK & 255) * (1f - f) + (PURPLE & 255) * f);
		return (r << 16) | (g << 8) | b;
	}

	private static void quad(VertexConsumer vc, PoseStack.Pose pose, float[] p0, float[] p1, float[] p2, float[] p3,
			int c0, int c1, int c2, int c3) {
		vc.addVertex(pose, p0[0], p0[1], p0[2]).setColor(c0);
		vc.addVertex(pose, p1[0], p1[1], p1[2]).setColor(c1);
		vc.addVertex(pose, p2[0], p2[1], p2[2]).setColor(c2);
		vc.addVertex(pose, p3[0], p3[1], p3[2]).setColor(c3);
		// Rückseite, damit das Band von beiden Seiten sichtbar ist
		vc.addVertex(pose, p3[0], p3[1], p3[2]).setColor(c3);
		vc.addVertex(pose, p2[0], p2[1], p2[2]).setColor(c2);
		vc.addVertex(pose, p1[0], p1[1], p1[2]).setColor(c1);
		vc.addVertex(pose, p0[0], p0[1], p0[2]).setColor(c0);
	}

	private static float[] toPose(Matrix4f m, float lx, float ly) {
		Vector3f v = new Vector3f();
		m.transformPosition(lx * MODEL_UNIT, ly * MODEL_UNIT, 0f, v);
		return new float[] {v.x, v.y, v.z};
	}

	/**
	 * Zeichnet den Schweif: Die Klinge zieht leuchtende Bänder (Pink -> Lila) hinter sich her,
	 * die sehr schnell verblassen. Beim Spin entsteht so der Kreis, beim Wurf die Kurve.
	 * Muss im Koordinatensystem von applyBase() aufgerufen werden.
	 */
	public static void submitTrail(SubmitNodeCollector collector, PoseStack ps, float partialTick, float side) {
		float t = cycleProgress(partialTick);
		if (t < 0f) return;

		final int n = 18;
		final float step = 0.5f / CYCLE_TICKS; // zeitlicher Abstand der Stützpunkte
		float[][] a = new float[n][];
		float[][] b = new float[n][];
		float[][] c = new float[n][];
		int count = 0;
		for (int i = 0; i < n; i++) {
			float ti = t - i * step;
			if (ti < 0f) break;
			PoseStack tmp = new PoseStack();
			tmp.translate(KNIFE_DX * side, KNIFE_DY, KNIFE_DZ);
			spinPose(tmp, ti, side);
			tmp.translate(PX * side, PY, PZ); // Item-Ursprung (Ring) in der Hand
			Matrix4f m = tmp.last().pose();
			a[i] = toPose(m, BLADE_MID[0], BLADE_MID[1]);
			b[i] = toPose(m, BLADE_TIP[0], BLADE_TIP[1]);
			c[i] = toPose(m, BLADE_TIP[0] * 1.35f, BLADE_TIP[1] * 1.35f);
			count++;
		}
		if (count < 2) return;

		final int cnt = count;
		collector.submitCustomGeometry(ps, RenderTypes.debugFilledBox(), (pose, vc) -> {
			for (int i = 0; i < cnt - 1; i++) {
				float f0 = 1f - (float) i / (cnt - 1);
				float f1 = 1f - (float) (i + 1) / (cnt - 1);
				int col0 = mix(1f - f0), col1 = mix(1f - f1);
				// Kern: Mitte -> Spitze
				quad(vc, pose, a[i], b[i], b[i + 1], a[i + 1],
						argb(0.55f * f0 * f0, col0), argb(0.65f * f0 * f0, col0),
						argb(0.65f * f1 * f1, col1), argb(0.55f * f1 * f1, col1));
				// Glühen: Spitze -> außen
				quad(vc, pose, b[i], c[i], c[i + 1], b[i + 1],
						argb(0.32f * f0 * f0, col0), argb(0.0f, col0),
						argb(0.0f, col1), argb(0.32f * f1 * f1, col1));
			}
		});
	}
}
