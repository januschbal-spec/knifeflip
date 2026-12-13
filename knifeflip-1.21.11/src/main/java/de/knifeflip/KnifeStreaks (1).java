package de.knifeflip;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** Pinke und lila Speed-Streifen links/rechts am Bildschirm, während das Karambit geflippt wird. */
public class KnifeStreaks {
	private static final int PINK = 0xFF4FD8;
	private static final int PURPLE = 0xA55BFF;
	private static final int GLOW = 0xFFD9F7;

	// Länge der einzelnen Streifen (Anteil der Bildschirmbreite) – feste Werte, damit nichts flackert
	private static final float[] LEN = {0.22f, 0.34f, 0.16f, 0.30f, 0.24f, 0.38f, 0.18f, 0.28f};

	public static void render(GuiGraphics g, DeltaTracker tickCounter) {
		if (!KnifeState.isDrawn()) return;
		float[] state = KnifeState.streakState();
		draw(g, state[0], -1);
		draw(g, state[1], 1);
	}

	private static int argb(float alpha01, int rgb) {
		int a = Math.max(0, Math.min(255, (int) (alpha01 * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	private static void draw(GuiGraphics g, float p, int dir) {
		if (p < 0f) return;
		int w = g.guiWidth();
		int h = g.guiHeight();

		float ease = 1f - (1f - p) * (1f - p) * (1f - p);
		float fade = (float) Math.pow(1f - p, 1.2);
		float startX = w * 0.60f; // ungefähr die Position des Messers

		for (int i = 0; i < LEN.length; i++) {
			int y = (int) (h * (0.46f + i * 0.048f));
			float stagger = (i % 2 == 0 ? 0f : 0.04f) * w;
			float head = startX + dir * (w * 0.50f * ease + stagger);
			float tail = head - dir * (LEN[i] * w);

			int x1 = (int) Math.max(0, Math.min(head, tail));
			int x2 = (int) Math.min(w, Math.max(head, tail));
			if (x2 <= x1) continue;

			int thick = Math.max(2, h / 130) + (i % 3 == 0 ? 2 : 0);
			int color = (i % 2 == 0) ? PINK : PURPLE;

			g.fill(x1, y, x2, y + thick, argb(0.75f * fade, color));
			g.fill(x1, y + thick / 2, x2, y + thick / 2 + 1, argb(0.55f * fade, GLOW)); // heller Kern
		}
	}
}
