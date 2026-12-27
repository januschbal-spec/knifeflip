package de.knifeflip;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Einstellungen, die du im Spiel selbst verändern kannst (Taste K = Einstellmodus).
 * Sie werden in der Datei config/knifeflip.properties gespeichert.
 */
public class KnifeTuning {
	// Messer relativ zur Hand (in Blöcken / Grad / Faktor)
	public static float knifeDx = -0.20f, knifeDy = 0f, knifeDz = 0.10f, knifeRot = -15f, knifeScale = 0.75f;
	// Hand + Messer zusammen
	public static float baseDx = 0f, baseDy = 0f, baseScale = 1f;
	// Größe der Hand/des Arms (immer gleich, auch ohne Messer). 1.0 = normal, kleiner = kleinere Hand
	public static float armScale = 0.75f;
	// Schweif (Nachbilder) an/aus
	public static boolean trail = true;
	// Hand wird beim Halten VOR dem Messer gezeichnet (Griff steckt in der Faust, Ring schaut oben raus)
	public static boolean handFront = true;
	// Messer in der linken Hand (true) oder in der rechten (false)
	public static boolean leftHand = false;
	private static final int CONFIG_VERSION = 3;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("knifeflip.properties");
	}

	private static float get(Properties p, String key, float def) {
		try {
			return Float.parseFloat(p.getProperty(key, String.valueOf(def)));
		} catch (NumberFormatException e) {
			return def;
		}
	}

	public static void reset() {
		knifeDx = -0.20f;
		knifeDy = 0f;
		knifeDz = 0.10f;
		knifeRot = -15f;
		knifeScale = 0.75f;
		baseDx = 0f;
		baseDy = 0f;
		baseScale = 1f;
		armScale = 0.75f;
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) return;
		try (InputStream in = Files.newInputStream(f)) {
			Properties p = new Properties();
			p.load(in);
			handFront = Boolean.parseBoolean(p.getProperty("handFront", String.valueOf(handFront)));
			// Alte Dateien (vor Version 2) enthielten die früheren Standardwerte -> neue Standardwerte behalten
			if (get(p, "cfgVersion", 1f) < CONFIG_VERSION) return;
			leftHand = Boolean.parseBoolean(p.getProperty("leftHand", String.valueOf(leftHand)));
			knifeDx = get(p, "knifeDx", knifeDx);
			knifeDy = get(p, "knifeDy", knifeDy);
			knifeDz = get(p, "knifeDz", knifeDz);
			knifeRot = get(p, "knifeRot", knifeRot);
			knifeScale = get(p, "knifeScale", knifeScale);
			baseDx = get(p, "baseDx", baseDx);
			baseDy = get(p, "baseDy", baseDy);
			baseScale = get(p, "baseScale", baseScale);
			armScale = get(p, "armScale", armScale);
			trail = Boolean.parseBoolean(p.getProperty("trail", String.valueOf(trail)));
		} catch (IOException | RuntimeException e) {
			// Datei kaputt: Standardwerte bleiben
		}
	}

	public static void save() {
		Properties p = new Properties();
		p.setProperty("knifeDx", String.valueOf(knifeDx));
		p.setProperty("knifeDy", String.valueOf(knifeDy));
		p.setProperty("knifeDz", String.valueOf(knifeDz));
		p.setProperty("knifeRot", String.valueOf(knifeRot));
		p.setProperty("knifeScale", String.valueOf(knifeScale));
		p.setProperty("baseDx", String.valueOf(baseDx));
		p.setProperty("baseDy", String.valueOf(baseDy));
		p.setProperty("baseScale", String.valueOf(baseScale));
		p.setProperty("armScale", String.valueOf(armScale));
		p.setProperty("trail", String.valueOf(trail));
		p.setProperty("handFront", String.valueOf(handFront));
		p.setProperty("leftHand", String.valueOf(leftHand));
		p.setProperty("cfgVersion", String.valueOf(CONFIG_VERSION));
		try (OutputStream out = Files.newOutputStream(file())) {
			p.store(out, "Knife Flip - Einstellungen (werden im Spiel mit der Taste K veraendert)");
		} catch (IOException e) {
			// ignorieren
		}
	}
}
