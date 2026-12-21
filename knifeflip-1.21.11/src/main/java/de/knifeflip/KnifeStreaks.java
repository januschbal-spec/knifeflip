package de.knifeflip;

import java.util.ArrayDeque;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Schweif: kleine Linien hinter dem Messer, die nur ganz kurz bleiben und schnell verblassen.
 * Rein optisch auf dem Bildschirm, nur clientseitig.
 */
public class KnifeStreaks {
	// ===== Einstellbar =====
	/** Etwa wo das Messer waagerecht auf dem Bildschirm sitzt (Anteil der Breite). */
	private static final float KNIFE_X = 0.60f;
	/** Drei Höhen (Klingenspitze, Mitte, Ring) – Anteil der Bildschirmhöhe. */
	private static final float[] LEVEL_Y = {0.46f, 0.57f, 0.68f};
	/** Wie weit der Schweif seitlich mit dem Messer ausschlägt (Anteil der Breite). */
	private static final float SWEEP = 0.14f;
	/** Wie lange eine Linie sichtbar bleibt (Millisekunden). */
	private static final long LIFETIME_MS = 170L;
	private static final int[] COLORS = {0xB86CFF, 0xFF4FD8, 0xE9C9FF};
	// =======================

	private record Sample(float x, int dir, long ms) {}

	private static final ArrayDeque<Sample> SAMPLES = new ArrayDeque<>();

	private static int argb(float alpha01, int rgb) {
		int a = Math.max(0, Math.min(255, (int) (alpha01 * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	public static void render(GuiGraphics g, DeltaTracker tickCounter) {
		long now = System.nanoTime() / 1_000_000L;

		if (!KnifeState.isDrawn()) {
			SAMPLES.clear();
			return;
		}
		if (KnifeState.isFlipping()) {
			SAMPLES.addLast(new Sample(KNIFE_X + KnifeState.lateralOffset() * SWEEP, KnifeState.flipDirection(), now));
		}
		while (!SAMPLES.isEmpty() && now - SAMPLES.peekFirst().ms() > LIFETIME_MS) {
			SAMPLES.pollFirst();
		}
		if (SAMPLES.isEmpty()) return;

		int w = g.guiWidth();
		int h = g.guiHeight();
		int thick = Math.max(2, h / 200);

		int i = 0;
		for (Sample s : SAMPLES) {
			float f = 1f - (now - s.ms()) / (float) LIFETIME_MS; // 1 = ganz frisch, 0 = weg
			float alpha = f * f * 0.9f;
			int len = (int) (w * 0.035f * (0.4f + f));
			int x = (int) (s.x() * w);
			// Die Linie zieht hinter dem Messer her (entgegen der Flip-Richtung)
			int x1 = s.dir() > 0 ? x - len : x;
			int x2 = x1 + len;
			for (int j = 0; j < LEVEL_Y.length; j++) {
				int y = (int) (LEVEL_Y[j] * h);
				int color = COLORS[(i + j) % COLORS.length];
				g.fill(x1, y, x2, y + thick, argb(alpha, color));
			}
			i++;
		}
	}
}
