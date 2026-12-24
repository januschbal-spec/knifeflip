package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Rein clientseitiger Zustand: Karambit gezogen? Läuft gerade der Trick?
 * Ablauf eines Tricks (wie im Vorbild-Video): schneller Ring-Spin um den Finger,
 * dann hochwerfen mit Überschlägen, fangen, kurz ausfedern.
 */
public class KnifeState {
	// ===== Hier kannst du Position, Größe und Tempo einstellen =====
	/** Hand + Messer Richtung Bildschirmmitte (größer = weiter nach links, bei Rechtshändern). */
	private static final float BASE_X = 0.12f;
	/** Hand + Messer nach oben (negativ = nach unten). */
	private static final float BASE_Y = 0.38f;
	/** Hand + Messer zur Kamera (positiv = näher). */
	private static final float BASE_Z = 0.0f;
	/** Gesamtgröße von Hand + Messer. */
	private static final float BASE_SCALE = 1.0f;
	/** Verschiebung des Messers relativ zur Hand (falls es nicht genau in der Faust sitzt). */
	private static final float KNIFE_DX = 0.0f, KNIFE_DY = 0.0f, KNIFE_DZ = 0.0f;
	/** Dauer eines ganzen Tricks in Ticks (20 Ticks = 1 Sekunde). Kleiner = schneller. */
	public static final int CYCLE_TICKS = 76;
	/** Anzahl Umdrehungen beim Ring-Spin. */
	private static final float SPIN_TURNS = 6f;
	/** Wurfhöhe (in Blöcken). */
	private static final float TOSS_HEIGHT = 0.45f;
	/** Neigung der Spin-Ebene in Grad (macht aus dem Kreis eine Ellipse wie im Video). */
	private static final float TILT = 38f;
	// ================================================================

	public static final int DRAW_TICKS = 10;

	/** Anteile des Tricks: Spin bis 0.48, Wurf bis 0.84, dann Fangen und Ausfedern. */
	private static final float PHASE_SPIN = 0.48f, PHASE_TOSS = 0.84f;

	private static final float PX = 0.56f, PY = -0.52f, PZ = -0.72f; // Handposition (Item-Ursprung)

	// Nachbilder (Schweif): so viele Kopien des Messers hängen hinterher
	public static final int GHOSTS = 6;
	private static final float GHOST_GAP = 0.55f / CYCLE_TICKS; // zeitlicher Abstand zwischen den Nachbildern

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static boolean autoFlip = false; // Dauer-Trick an/aus

	/** Schlag-Effekt (Linksklick): lila Halbmond-Schwung */
	public static final int SLASH_TICKS = 8;
	private static int slashLeft = 0;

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
			slashLeft = 0;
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
		if (slashLeft > 0) slashLeft--;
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

		ps.translate(BASE_X * side + KnifeTuning.baseDx, BASE_Y + KnifeTuning.baseDy, BASE_Z);
		ps.translate(px, PY, PZ);
		float bs = BASE_SCALE * KnifeTuning.baseScale;
		ps.scale(bs, bs, bs);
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
		knifeFrame(ps, side);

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

		// Beim Schlagen: Messer schlägt nach vorne durch
		float su = slashProgress(partialTick);
		if (su >= 0f) {
			float swing = (float) Math.sin(Math.PI * Math.min(1f, su * 1.25f));
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.ZP.rotationDegrees(side * 85f * swing));
			ps.translate(0f, 0f, -0.05f * swing);
			ps.translate(-px, -PY, -PZ);
		}
	}

	// ----- Arm kleiner machen, solange der Trick läuft -----

	private static float armEnvelope(float partialTick) {
		float t = cycleProgress(partialTick);
		if (t < 0f) return 0f;
		return clamp01(Math.min(Math.min(t / 0.06f, (1f - t) / 0.10f), 1f));
	}

	/** Nur für die Hand/den Arm: schrumpft und rutscht beim Trick etwas aus dem Weg. */
	public static void applyArm(PoseStack ps, float partialTick, float side) {
		float e = armEnvelope(partialTick);
		if (e <= 0f) return;
		e = e * e * (3f - 2f * e);
		final float px = PX * side;
		ps.translate(0.07f * side * e, -0.12f * e, 0f);
		ps.translate(px, PY, PZ);
		float sc = 1f - 0.40f * e;
		ps.scale(sc, sc, sc);
		ps.translate(-px, -PY, -PZ);
	}

	// ----- Schlag-Effekt -----

	private static final ItemStack[] SLASH_STACKS = new ItemStack[3];

	/** Startet den Schlag. Gibt true zurück, wenn er gestartet wurde. */
	public static boolean startSlash() {
		if (drawn && slashLeft == 0) {
			slashLeft = SLASH_TICKS;
			return true;
		}
		return false;
	}

	public static float slashProgress(float partialTick) {
		if (slashLeft == 0) return -1f;
		return clamp01(1f - (slashLeft - partialTick) / SLASH_TICKS);
	}

	/** Der Halbmond wird im Verlauf blasser (3 Stufen). */
	public static ItemStack slashStack(float u) {
		int i = u < 0.35f ? 0 : (u < 0.7f ? 1 : 2);
		if (SLASH_STACKS[i] == null) {
			ItemStack st = new ItemStack(Items.STICK);
			st.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("knifeflip", "slash" + i));
			SLASH_STACKS[i] = st;
		}
		return SLASH_STACKS[i];
	}

	/** Lage des Halbmonds: schwingt von rechts nach links durch und wird dabei größer. */
	public static void applySlashPose(PoseStack ps, float u, float side) {
		final float px = PX * side;
		float e = easeOut(u);
		ps.translate(px, PY, PZ);
		ps.translate(0f, 0.03f, 0.08f);
		ps.mulPose(Axis.ZP.rotationDegrees(side * (28f - 60f * e)));
		float sc = 0.75f + 0.55f * e;
		ps.scale(sc, sc, sc);
		ps.translate(-px, -PY, -PZ);
	}

	/** Lage des Messers relativ zur Hand (einstellbar im Spiel mit der Taste K). */
	private static void knifeFrame(PoseStack ps, float side) {
		final float px = PX * side;
		ps.translate(KNIFE_DX + KnifeTuning.knifeDx, KNIFE_DY + KnifeTuning.knifeDy, KNIFE_DZ + KnifeTuning.knifeDz);
		ps.translate(px, PY, PZ);
		ps.mulPose(Axis.ZP.rotationDegrees(KnifeTuning.knifeRot));
		float ks = KnifeTuning.knifeScale;
		ps.scale(ks, ks, ks);
		ps.translate(-px, -PY, -PZ);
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

	// ----- Schweif: durchsichtige Nachbilder des Messers -----

	private static final ItemStack[] GHOST_STACKS = new ItemStack[GHOSTS];

	/** Nachbild Nummer i (0 = frisch/hell ... GHOSTS-1 = alt/blass); nur zur Darstellung. */
	public static ItemStack ghostStack(int i) {
		if (GHOST_STACKS[i] == null) {
			ItemStack st = new ItemStack(Items.STICK);
			st.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("knifeflip", "ghost" + i));
			GHOST_STACKS[i] = st;
		}
		return GHOST_STACKS[i];
	}

	public static boolean trailEnabled() {
		return KnifeTuning.trail;
	}

	/** Zeitpunkt (0..1) des i-ten Nachbilds (i = 1..GHOSTS) oder -1, wenn es nicht angezeigt wird. */
	public static float ghostTime(float partialTick, int i) {
		float t = cycleProgress(partialTick);
		if (t < 0f) return -1f;
		float ti = t - i * GHOST_GAP;
		return ti < 0f ? -1f : ti;
	}

	/** Lage des i-ten Nachbilds: wie das Messer, nur zu einem früheren Zeitpunkt und minimal nach hinten versetzt. */
	public static void applyGhostPose(PoseStack ps, float ti, float side, int i) {
		knifeFrame(ps, side);
		ps.translate(0f, 0f, -0.004f * i);
		spinPose(ps, ti, side);
	}
}
