package de.knifeflip;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Rein clientseitiger Zustand: Karambit gezogen? Läuft gerade ein Trick? */
public class KnifeState {
	public static final int DRAW_TICKS = 10;

	// Tricks: 0 = Finger-Spin (dreimal um den Ring), 1 = Rückwärts-Spin und Toss
	private static final int[] TRICK_TICKS = {40, 36};
	private static final int[] ORDER = {0, 1};

	private static boolean drawn = false;
	private static int drawAge = 0;
	private static int idleAge = 0;
	private static int trickLeft = 0;
	private static int trickTotal = 40;
	private static int trickType = 0;
	private static int nextTrick = 0;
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
			nextTrick = 0;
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

	/** Startet den nächsten Trick, falls nicht gerade einer läuft. Gibt true zurück, wenn einer gestartet wurde. */
	public static boolean startFlip() {
		if (drawn && trickLeft == 0) {
			trickType = ORDER[nextTrick % ORDER.length];
			trickTotal = TRICK_TICKS[trickType];
			trickLeft = trickTotal;
			nextTrick++;
			return true;
		}
		return false;
	}

	public static void tick() {
		if (drawn && drawAge < DRAW_TICKS) drawAge++;
		if (drawn) idleAge++;
		if (trickLeft > 0) trickLeft--;
	}

	/** Streifen gibt es nicht mehr; bleibt nur, damit KnifeStreaks weiter kompiliert. */
	public static float[] streakState() {
		return new float[] {-1f, -1f};
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	private static float easeOut(float u) {
		return 1f - (float) Math.pow(1f - u, 3);
	}

	private static float easeInOut(float u) {
		return u < 0.5f ? 4f * u * u * u : 1f - (float) Math.pow(-2f * u + 2f, 3) / 2f;
	}

	/** Trick 0: Karambit wirbelt dreimal um den Finger im Ring, bremst ab und wird gefangen. */
	private static void fingerSpin(PoseStack ps, float t, float side) {
		float spinEnd = 0.74f;
		float u = Math.min(t / spinEnd, 1f);
		float angle = -1080f * easeInOut(u);
		float wobble = 0f;
		if (t > spinEnd) {
			float w = (t - spinEnd) / (1f - spinEnd);
			wobble = 9f * (float) (Math.exp(-4.5 * w) * Math.cos(11.0 * w)); // Auspendeln beim Fangen
		}
		ps.translate(0f, 0.05f * (float) Math.sin(Math.PI * u), 0f);
		ps.mulPose(Axis.ZP.rotationDegrees(side * 7f * (float) Math.sin(2.0 * Math.PI * u)));
		ps.mulPose(Axis.YP.rotationDegrees(side * 10f * (float) Math.sin(Math.PI * u)));
		ps.mulPose(Axis.XP.rotationDegrees(angle + wobble));
	}

	/** Trick 1: zwei schnelle Rückwärts-Spins, dann hochwerfen, eine Rolle vorwärts und fangen. */
	private static void spinAndToss(PoseStack ps, float t, float side) {
		float split = 0.5f;
		if (t < split) {
			float u = t / split;
			ps.mulPose(Axis.ZP.rotationDegrees(side * -6f * (float) Math.sin(Math.PI * u)));
			ps.mulPose(Axis.XP.rotationDegrees(720f * easeInOut(u)));
		} else {
			float v = (t - split) / (1f - split);
			float arc = (float) Math.sin(Math.PI * v);
			ps.translate(0f, 0.30f * arc, -0.05f * arc);
			ps.mulPose(Axis.YP.rotationDegrees(side * 12f * arc));
			ps.mulPose(Axis.XP.rotationDegrees(-360f * easeOut(v)));
		}
	}

	/** Ziehen, leichtes Wippen und Tricks – direkt vor dem Rendern des Messers auf die Matrix angewandt. */
	public static void applyAnimations(PoseStack poseStack, float partialTick, float side) {
		// Drehpunkt ungefähr an der Handposition (dort sitzt der Finger im Ring)
		final float px = 0.56f * side, py = -0.52f, pz = -0.72f;

		// 1) Ziehen: Messer wird nach oben geschnippt und dreht sich fast einmal in Position
		float d = clamp01((drawAge + partialTick) / DRAW_TICKS);
		float de = easeOut(d);
		poseStack.translate(0f, -(1f - de) * 0.6f, 0f);
		if (d < 1f) {
			poseStack.translate(px, py, pz);
			poseStack.mulPose(Axis.XP.rotationDegrees(-320f * (1f - de) * (1f - de)));
			poseStack.mulPose(Axis.ZP.rotationDegrees(25f * side * (1f - de)));
			poseStack.translate(-px, -py, -pz);
		}

		if (trickLeft == 0) {
			// 2) Idle: leichtes Wippen
			float a = idleAge + partialTick;
			poseStack.translate(px, py, pz);
			poseStack.mulPose(Axis.ZP.rotationDegrees(3.0f * side * (float) Math.sin(a * 0.13f)));
			poseStack.mulPose(Axis.XP.rotationDegrees(2.0f * (float) Math.sin(a * 0.09f + 1f)));
			poseStack.translate(-px, -py, -pz);
			return;
		}

		// 3) Tricks
		float t = clamp01(1f - (trickLeft - partialTick) / trickTotal);
		poseStack.translate(px, py, pz);
		if (trickType == 0) {
			fingerSpin(poseStack, t, side);
		} else {
			spinAndToss(poseStack, t, side);
		}
		poseStack.translate(-px, -py, -pz);
	}
}
