package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Rein clientseitiger Zustand und Animationen des Karambits.
 *
 * Ablauf der Dauer-Animation (H), wie im Vorbild-Video:
 *   1) Ring-Spin: Das Messer rotiert so schnell, dass man nur einen riesigen lila Bogen um die Faust sieht.
 *   2) Abbremsen: Das Messer taucht wieder auf und bleibt senkrecht stehen.
 *   3) Wurf: Es fliegt hoch, überschlägt sich und kommt zurück.
 *   4) Fangen: kurz ausfedern, dann wieder halten.
 *
 * Linksklick (Schlag): Das Messer fliegt nach links über den Bildschirm, zieht einen langen dünnen
 * lila Schweif hinter sich her und kommt zurück in die Hand.
 */
public class KnifeState {
	// ===== Einstellungen =====
	private static final float BASE_X = 0.12f, BASE_Y = 0.38f, BASE_Z = 0.0f, BASE_SCALE = 1.0f;
	private static final float KNIFE_DX = 0.0f, KNIFE_DY = 0.0f, KNIFE_DZ = 0.0f;
	/** Dauer der Dauer-Animation in Ticks (20 Ticks = 1 Sekunde). */
	public static final int CYCLE_TICKS = 80;
	/** Wurfhöhe in Blöcken. */
	private static final float TOSS_HEIGHT = 0.55f;
	/** Neigung des Spin-Rings in Grad. */
	private static final float RING_TILT = 25f;
	/** Wie weit das Messer beim Schlag nach links fliegt (Blöcke). */
	private static final float SLASH_REACH = 0.80f;
	public static final int SLASH_TICKS = 22;
	public static final int DRAW_TICKS = 10;
	// ==========================

	// Anteile der Dauer-Animation (0..1)
	private static final float PA = 0.35f;  // bis hier: Ring-Spin (Messer unsichtbar)
	private static final float PB = 0.47f;  // Abbremsen bis zur senkrechten Stellung
	private static final float PC = 0.52f;  // kurz senkrecht halten
	private static final float PD = 0.88f;  // Wurf; danach Fangen und Ausfedern

	private static final float PX = 0.56f, PY = -0.52f, PZ = -0.72f; // Handposition (Item-Ursprung)

	/** Beim Flippen rutscht das Messer zusätzlich so weit nach links (Blöcke), damit es nicht über die Faust nach rechts schwingt. */
	private static final float FLIP_SHIFT = 0.28f;

	public static final int GHOSTS = 6;
	private static final float GHOST_GAP = 0.55f / CYCLE_TICKS;

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static int slashLeft = 0;
	private static boolean autoFlip = false;

	// ----- Items, die nur zur Darstellung dienen (werden nie an den Server gesendet) -----

	private static final Map<String, ItemStack> STACKS = new HashMap<>();

	private static ItemStack modelStack(String name) {
		return STACKS.computeIfAbsent(name, n -> {
			ItemStack st = new ItemStack(Items.STICK);
			st.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("knifeflip", n));
			return st;
		});
	}

	/** Wird kurz während unseres Zeichnens auf true gesetzt: Das Spiel soll dann den LINKEN Arm benutzen. */
	public static boolean forceLeftArm = false;

	public static ItemStack stack(float side) {
		return modelStack(side < 0f ? "knife_l" : "knife");
	}

	public static ItemStack ghostStack(int i, float side) {
		return modelStack("ghost" + i + (side < 0f ? "_l" : ""));
	}

	public static ItemStack ringStack(int stage) {
		return modelStack("spinring" + stage);
	}

	public static ItemStack bandStack(int stage) {
		return modelStack("band" + stage);
	}

	// ----- Zustand -----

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
			autoFlip = false; // Messer weg (z. B. Item in der Hotbar gewählt) = Dauer-Animation aus
		}
	}

	public static boolean isAutoFlip() {
		return autoFlip;
	}

	public static void toggleAutoFlip() {
		if (drawn) autoFlip = !autoFlip;
	}

	/** Startet die Dauer-Animation, falls nichts anderes läuft. */
	public static boolean startFlip() {
		if (drawn && trickLeft == 0 && slashLeft == 0 && drawAge >= DRAW_TICKS) {
			trickLeft = CYCLE_TICKS;
			return true;
		}
		return false;
	}

	/** Startet den Schlag (Linksklick). */
	public static boolean startSlash() {
		if (drawn && slashLeft == 0 && drawAge >= DRAW_TICKS) {
			trickLeft = 0;
			slashLeft = SLASH_TICKS;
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

	private static float smooth(float u) {
		u = clamp01(u);
		return u * u * (3f - 2f * u);
	}

	private static float cycleProgress(float partialTick) {
		if (trickLeft == 0) return -1f;
		return clamp01(1f - (trickLeft - partialTick) / CYCLE_TICKS);
	}

	public static float slashProgress(float partialTick) {
		if (slashLeft == 0) return -1f;
		return clamp01(1f - (slashLeft - partialTick) / SLASH_TICKS);
	}

	// ----- Hand + Messer gemeinsam -----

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
		if (t >= PD) {
			float w = (t - PD) / (1f - PD);
			ps.translate(0f, 0.035f * (float) (Math.exp(-5.0 * w) * Math.sin(11.0 * w)), 0f);
		} else if (t >= PC) {
			float v = (t - PC) / (PD - PC);
			ps.translate(0f, 0.03f * (float) Math.sin(Math.PI * Math.min(1f, v * 5f)), 0f);
		}
	}

	// ----- Arm wird beim Trick kleiner -----

	private static float armEnvelope(float partialTick) {
		float e = 0f;
		float t = cycleProgress(partialTick);
		if (t >= 0f) e = Math.max(e, clamp01(Math.min(Math.min(t / 0.06f, (1f - t) / 0.10f), 1f)));
		float s = slashProgress(partialTick);
		if (s >= 0f) e = Math.max(e, clamp01(Math.min(Math.min(s / 0.10f, (1f - s) / 0.15f), 1f)));
		return e;
	}

	/**
	 * Nur für die Hand/den Arm: Der Arm arbeitet mit.
	 *  - Ring-Spin: das Handgelenk kreist und wackelt mit dem Messer
	 *  - Wurf: Ruck nach oben beim Abwurf, danach folgt der Arm dem Messer
	 *  - Fangen: Arm fängt ab und federt nach
	 *  - Schlag: Arm schwingt mit nach links
	 */
	public static void applyArm(PoseStack ps, float partialTick, float side) {
		final float px = PX * side;
		float tx = 0f, ty = 0f, rz = 0f;

		float t = cycleProgress(partialTick);
		if (t >= 0f) {
			float a = idleAge + partialTick;
			if (t < PB) {
				float w = a * 0.95f;
				tx = 0.030f * (float) Math.cos(w);
				ty = 0.024f * (float) Math.sin(w);
				rz = 8f * side * (float) Math.sin(w * 1.0f);
			} else if (t < PD) {
				float v = clamp01((t - PC) / (PD - PC));
				float flick = (float) Math.sin(Math.PI * Math.min(1f, v * 5f));
				float follow = (float) Math.sin(Math.PI * v);
				ty = 0.16f * flick + 0.05f * follow;
				tx = -0.05f * side * follow;
				rz = side * (-16f * flick + 7f * follow);
			} else {
				float w = (t - PD) / (1f - PD);
				ty = -0.07f * (float) (Math.exp(-5.0 * w) * Math.sin(11.0 * w));
				rz = side * 9f * (float) (Math.exp(-5.0 * w) * Math.cos(11.0 * w));
			}
		}

		float su = slashProgress(partialTick);
		if (su >= 0f) {
			float[] o = new float[3];
			slashOffset(su, side, o);
			float swing = (float) Math.sin(Math.PI * Math.min(1f, su * 1.3f));
			tx += o[0] * 0.35f;
			ty += o[1] * 0.60f;
			rz += side * 24f * swing;
		}

		ps.translate(tx, ty, 0f);
		ps.translate(px, PY, PZ);
		ps.mulPose(Axis.ZP.rotationDegrees(rz));
		float sc = KnifeTuning.armScale; // Hand bleibt immer gleich groß
		ps.scale(sc, sc, sc);
		ps.translate(-px, -PY, -PZ);
	}

	/** Kleine Hand auch ohne Messer: gleiche Größe wie mit Messer, an der Faust verankert. */
	/** Tiefe, um die die Hand beim Halten vor das Messer rückt (Blöcke). */
	private static final float FRONT_DEPTH = 0.32f;

	/** Hält die Hand das Messer gerade (Messer sitzt an der Faust)? Dann kommt die Hand VOR das Messer. */
	public static boolean handHoldsKnife(float partialTick) {
		if (!drawn || !KnifeTuning.handFront) return false;
		if (slashProgress(partialTick) >= 0f) return false;
		float t = cycleProgress(partialTick);
		return t < 0f || (t >= PB && t < PC) || t >= PD;
	}

	/**
	 * Schiebt alles Folgende näher zur Kamera, ohne dass es größer oder verschoben wirkt
	 * (gleichmäßig verkleinern um den Kamerapunkt). Muss ganz außen vor applyBase() stehen.
	 */
	public static void applyFrontDepth(PoseStack ps) {
		float s = (0.72f - FRONT_DEPTH) / 0.72f;
		ps.scale(s, s, s);
	}

	public static void applySmallHand(PoseStack ps, float side) {
		final float px = PX * side;
		float sc = KnifeTuning.armScale;
		ps.translate(px, PY, PZ);
		ps.scale(sc, sc, sc);
		ps.translate(-px, -PY, -PZ);
	}

	// ----- Messer -----

	/** Seitlicher Versatz während der Dauer-Animation (t = 0..1, kleiner 0 = keine Animation). */
	private static float flipShift(float t) {
		if (t < 0f) return 0f;
		float env = smooth(clamp01(Math.min(t / 0.05f, (1f - t) / 0.08f)));
		return -FLIP_SHIFT * env;
	}

	/** Lage des Messers relativ zur Hand (einstellbar im Spiel mit der Taste K). */
	private static void knifeFrame(PoseStack ps, float side) {
		final float px = PX * side;
		ps.translate(KNIFE_DX + KnifeTuning.knifeDx, KNIFE_DY + KnifeTuning.knifeDy, KNIFE_DZ + KnifeTuning.knifeDz);
		ps.translate(px, PY, PZ);
		ps.mulPose(Axis.ZP.rotationDegrees(KnifeTuning.knifeRot * side));
		float ks = KnifeTuning.knifeScale;
		ps.scale(ks, ks, ks);
		ps.translate(-px, -PY, -PZ);
	}

	/** Ist das Messer gerade unsichtbar (Ring-Spin: man sieht nur den Bogen)? */
	public static boolean knifeHidden(float partialTick) {
		float t = cycleProgress(partialTick);
		return t >= 0f && t < PA;
	}

	public static void applySpin(PoseStack ps, float partialTick, float side) {
		final float px = PX * side;
		knifeFrame(ps, side);
		ps.translate(flipShift(cycleProgress(partialTick)) * side, 0f, 0f);

		// Ziehen: Messer wird hochgeschnippt und dreht sich fast einmal in die Hand
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		if (d < 1f) {
			float de = easeOut(d);
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.XP.rotationDegrees(-320f * (1f - de) * (1f - de)));
			ps.mulPose(Axis.ZP.rotationDegrees(25f * side * (1f - de)));
			ps.translate(-px, -PY, -PZ);
		}

		float su = slashProgress(partialTick);
		if (su >= 0f) {
			float[] o = new float[3];
			slashOffset(su, side, o);
			ps.translate(o[0], o[1], 0.05f);
			ps.translate(px, PY, PZ);
			ps.mulPose(Axis.ZP.rotationDegrees(o[2] * side));
			ps.translate(-px, -PY, -PZ);
			return;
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

	/** Messerlage zum Zeitpunkt t (0..1) der Dauer-Animation. Positive Drehung = gegen den Uhrzeigersinn. */
	private static void spinPose(PoseStack ps, float t, float side) {
		final float px = PX * side;
		float roll, dx = 0f, dy = 0f, dz = 0f, tilt = 0f;

		if (t < PA) {
			roll = 630f + 160f * (t - PA) * CYCLE_TICKS;   // rast herum (Messer ist dabei unsichtbar)
			tilt = RING_TILT;
		} else if (t < PB) {
			float u = (t - PA) / (PB - PA);
			roll = 1350f - 720f * (float) Math.pow(1f - u, 2.2);   // bremst bis senkrecht ab
			tilt = RING_TILT * (1f - smooth(u));
		} else if (t < PC) {
			roll = 1350f;                                           // steht senkrecht in der Hand
		} else if (t < PD) {
			float v = (t - PC) / (PD - PC);
			float arc = 4f * v * (1f - v);
			roll = 1350f + 810f * smooth(v);                        // überschlägt sich in der Luft
			dy = TOSS_HEIGHT * arc;
			dx = -0.22f * side * (float) Math.sin(Math.PI * v);
			dz = 0.08f * arc;
		} else {
			float w = (t - PD) / (1f - PD);
			roll = 2160f + 14f * (float) (Math.exp(-4.5 * w) * Math.cos(13.0 * w));   // gefangen, federt aus
			dy = -0.03f * (float) (Math.exp(-5.0 * w) * Math.sin(13.0 * w));
		}

		ps.translate(px, PY, PZ);
		ps.translate(dx, dy, dz);
		ps.mulPose(Axis.YP.rotationDegrees(tilt * side));
		ps.mulPose(Axis.ZP.rotationDegrees(roll * side));
		ps.mulPose(Axis.YP.rotationDegrees(-tilt * side));
		ps.translate(-px, -PY, -PZ);
	}

	// ----- Schlag: Messer fliegt nach links und zurück -----

	/** Ergebnis: o[0] = x, o[1] = y (Blöcke), o[2] = Drehung (Grad). */
	private static void slashOffset(float u, float side, float[] o) {
		float x, y, roll;
		if (u < 0.42f) {
			float v = u / 0.42f, e = easeOut(v);
			x = -SLASH_REACH * side * e;
			y = 0.10f * (float) Math.sin(Math.PI * v);
			roll = 720f * e;
		} else if (u < 0.55f) {
			float v = (u - 0.42f) / 0.13f;
			x = -SLASH_REACH * side;
			y = 0.02f * (float) Math.sin(Math.PI * v);
			roll = 720f + 25f * v;
		} else {
			float v = (u - 0.55f) / 0.45f, e = smooth(v);
			x = -SLASH_REACH * side * (1f - e);
			y = 0.10f * (float) Math.sin(Math.PI * v);
			roll = 745f + (1080f - 745f) * e;
		}
		o[0] = x;
		o[1] = y;
		o[2] = roll;
	}

	/** Stufe des Schlag-Schweifs (0 = kräftig .. 2 = blass) oder -1, wenn keiner angezeigt wird. */
	public static int bandStage(float partialTick) {
		float u = slashProgress(partialTick);
		if (u < 0f) return -1;
		return u < 0.55f ? 0 : (u < 0.8f ? 1 : 2);
	}

	/** Spannt das Schweif-Band von der Faust bis zum Messer. */
	public static void applyBandPose(PoseStack ps, float partialTick, float side) {
		float u = slashProgress(partialTick);
		float[] o = new float[3];
		slashOffset(u, side, o);
		float dist = (float) Math.hypot(o[0], o[1]);
		final float px = PX * side;
		ps.translate(KNIFE_DX + KnifeTuning.knifeDx, KNIFE_DY + KnifeTuning.knifeDy, KNIFE_DZ + KnifeTuning.knifeDz);
		ps.translate(px, PY, PZ);
		ps.translate(o[0] / 2f, o[1] / 2f, 0.03f);
		float ang = (float) Math.toDegrees(Math.atan2(o[1], o[0])) - 180f;
		ps.mulPose(Axis.ZP.rotationDegrees(ang));
		ps.scale(Math.max(dist, 0.01f), 0.30f, 1f);
		ps.translate(-px, -PY, -PZ);
	}

	public static boolean bandVisible(float partialTick) {
		float u = slashProgress(partialTick);
		if (u < 0f) return false;
		float[] o = new float[3];
		slashOffset(u, 1f, o);
		return Math.hypot(o[0], o[1]) > 0.06;
	}

	// ----- Spin-Ring: der große lila Bogen um die Faust -----

	/** Stärke des Rings (0 = kräftig .. 2 = blass) oder -1, wenn keiner angezeigt wird. */
	public static int ringStage(float partialTick) {
		float t = cycleProgress(partialTick);
		if (t < 0f) return -1;
		if (t < 0.02f) return 1;
		if (t < PA) return 0;
		if (t < PA + 0.04f) return 1;
		if (t < PB) return 2;
		return -1;
	}

	public static void applyRingPose(PoseStack ps, float partialTick, float side) {
		float t = cycleProgress(partialTick);
		final float px = PX * side;
		// Der Ring sitzt dort, wo das Messer gehalten wird (links an der Hand)
		ps.translate(KNIFE_DX + KnifeTuning.knifeDx, KNIFE_DY + KnifeTuning.knifeDy, KNIFE_DZ + KnifeTuning.knifeDz);
		ps.translate(flipShift(t) * side, 0f, 0f);
		ps.translate(px, PY, PZ);
		ps.translate(0f, 0f, 0.02f);
		ps.mulPose(Axis.YP.rotationDegrees(RING_TILT * side));
		ps.mulPose(Axis.ZP.rotationDegrees(Math.max(t, 0f) * 400f));   // schimmert leicht
		ps.translate(-px, -PY, -PZ);
	}

	// ----- Schweif aus Nachbildern (nur beim Wurf sichtbar) -----

	public static boolean trailEnabled() {
		return KnifeTuning.trail;
	}

	public static float ghostTime(float partialTick, int i) {
		float t = cycleProgress(partialTick);
		if (t < 0f) return -1f;
		float ti = t - i * GHOST_GAP;
		return ti < 0f ? -1f : ti;
	}

	public static void applyGhostPose(PoseStack ps, float ti, float side, int i) {
		knifeFrame(ps, side);
		ps.translate(flipShift(ti) * side, 0f, -0.004f * i);
		spinPose(ps, ti, side);
	}
}
