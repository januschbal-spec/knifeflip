package de.knifeflip;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class KnifeFlipClient implements ClientModInitializer {

	private static boolean tuning = false;
	private static int tuneTick = 0;
	private static boolean prevAttack = false;

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyBindingHelper.registerKeyBinding(
				new KeyMapping(name, InputConstants.Type.KEYSYM, code, category));
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("knifeflip", "keys"));

		// Beide Tasten lassen sich unter Optionen > Steuerung > "Knife Flip" ändern.
		KeyMapping drawKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.knifeflip.draw", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
		KeyMapping flipKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.knifeflip.flip", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

		// Einstellmodus: Messer und Hand im Spiel selbst verschieben (wird gespeichert)
		KeyMapping trailKey = key("key.knifeflip.trail", GLFW.GLFW_KEY_J, category);
		KeyMapping frontKey = key("key.knifeflip.handfront", GLFW.GLFW_KEY_U, category);
		KeyMapping sideKey = key("key.knifeflip.hand", GLFW.GLFW_KEY_O, category);
		KeyMapping tuneKey = key("key.knifeflip.tune", GLFW.GLFW_KEY_K, category);
		KeyMapping kUp = key("key.knifeflip.up", GLFW.GLFW_KEY_UP, category);
		KeyMapping kDown = key("key.knifeflip.down", GLFW.GLFW_KEY_DOWN, category);
		KeyMapping kLeft = key("key.knifeflip.left", GLFW.GLFW_KEY_LEFT, category);
		KeyMapping kRight = key("key.knifeflip.right", GLFW.GLFW_KEY_RIGHT, category);
		KeyMapping kNear = key("key.knifeflip.near", GLFW.GLFW_KEY_PAGE_UP, category);
		KeyMapping kFar = key("key.knifeflip.far", GLFW.GLFW_KEY_PAGE_DOWN, category);
		KeyMapping kRotL = key("key.knifeflip.rotl", GLFW.GLFW_KEY_HOME, category);
		KeyMapping kRotR = key("key.knifeflip.rotr", GLFW.GLFW_KEY_END, category);
		KeyMapping kBig = key("key.knifeflip.big", GLFW.GLFW_KEY_INSERT, category);
		KeyMapping kSmall = key("key.knifeflip.small", GLFW.GLFW_KEY_DELETE, category);
		KeyMapping kAll = key("key.knifeflip.all", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
		KeyMapping kReset = key("key.knifeflip.reset", GLFW.GLFW_KEY_BACKSPACE, category);

		KnifeTuning.load();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			KnifeState.tick();

			if (client.player == null) {
				KnifeState.setDrawn(false);
				return;
			}

			// Sobald irgendwas in der Hand ist, verschwindet das Messer automatisch.
			if (KnifeState.isDrawn() && !client.player.getMainHandItem().isEmpty()) {
				KnifeState.setDrawn(false);
			}

			// Linksklick mit gezogenem Messer = Schlag-Effekt (der normale Schlag im Spiel bleibt unverändert)
			boolean attackDown = client.options.keyAttack.isDown();
			if (attackDown && !prevAttack && client.screen == null && KnifeState.isDrawn()) {
				if (KnifeState.startSlash()) {
					play(client, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f);
				}
			}
			prevAttack = attackDown;

			while (drawKey.consumeClick()) {
				if (KnifeState.isDrawn()) {
					KnifeState.setDrawn(false);
					play(client, SoundEvents.ARMOR_EQUIP_CHAIN, 1.2f);
				} else if (client.player.getMainHandItem().isEmpty()) {
					KnifeState.setDrawn(true);
					play(client, SoundEvents.ARMOR_EQUIP_IRON, 1.5f);
				}
			}

			// ---- Schweif an/aus (Taste J) ----
			while (trailKey.consumeClick()) {
				KnifeTuning.trail = !KnifeTuning.trail;
				KnifeTuning.save();
				client.gui.setOverlayMessage(Component.literal(
						KnifeTuning.trail ? "Schweif: AN" : "Schweif: AUS"), false);
			}

			// ---- Linke/rechte Hand (Taste O) ----
			while (sideKey.consumeClick()) {
				KnifeTuning.leftHand = !KnifeTuning.leftHand;
				KnifeTuning.save();
				client.gui.setOverlayMessage(Component.literal(
						KnifeTuning.leftHand ? "Messer in der LINKEN Hand" : "Messer in der RECHTEN Hand"), false);
			}

			// ---- Hand vor/hinter dem Messer (Taste U) ----
			while (frontKey.consumeClick()) {
				KnifeTuning.handFront = !KnifeTuning.handFront;
				KnifeTuning.save();
				client.gui.setOverlayMessage(Component.literal(
						KnifeTuning.handFront ? "Hand vor dem Messer: AN" : "Hand vor dem Messer: AUS"), false);
			}

			// ---- Einstellmodus (Taste K) ----
			while (tuneKey.consumeClick()) {
				tuning = !tuning;
				if (tuning) {
					client.player.displayClientMessage(Component.literal(
							"Einstellmodus AN (nur mit gezogenem Messer): Pfeiltasten = Messer verschieben, "
									+ "Bild hoch/runter = naeher/weiter, Pos1/Ende = drehen, Einfg/Entf = Groesse, "
									+ "Rechts-Shift + Pfeile = Hand und Messer zusammen, Rueck = zuruecksetzen, "
									+ "K = speichern und beenden"), false);
				} else {
					KnifeTuning.save();
					client.player.displayClientMessage(Component.literal("Einstellungen gespeichert."), false);
				}
			}
			if (tuning && KnifeState.isDrawn()) {
				float mx = (kRight.isDown() ? 1f : 0f) - (kLeft.isDown() ? 1f : 0f);
				float my = (kUp.isDown() ? 1f : 0f) - (kDown.isDown() ? 1f : 0f);
				float mz = (kNear.isDown() ? 1f : 0f) - (kFar.isDown() ? 1f : 0f);
				float mr = (kRotL.isDown() ? 1f : 0f) - (kRotR.isDown() ? 1f : 0f);
				float ms = (kBig.isDown() ? 1f : 0f) - (kSmall.isDown() ? 1f : 0f);
				if (kReset.isDown()) {
					KnifeTuning.reset();
				}
				float step = 0.008f;
				if (kAll.isDown()) {
					KnifeTuning.baseDx += mx * step;
					KnifeTuning.baseDy += my * step;
					KnifeTuning.baseScale = Math.max(0.3f, Math.min(3f, KnifeTuning.baseScale * (1f + ms * 0.01f)));
					KnifeTuning.armScale = Math.max(0.3f, Math.min(1.5f, KnifeTuning.armScale * (1f + mz * 0.01f)));
				} else {
					KnifeTuning.knifeDx += mx * step;
					KnifeTuning.knifeDy += my * step;
					KnifeTuning.knifeDz += mz * step;
					KnifeTuning.knifeRot += mr * 1.5f;
					KnifeTuning.knifeScale = Math.max(0.3f, Math.min(3f, KnifeTuning.knifeScale * (1f + ms * 0.01f)));
				}
				tuneTick++;
				if (tuneTick % 4 == 0) {
					client.gui.setOverlayMessage(Component.literal(String.format(java.util.Locale.ROOT,
							"Messer: x %.2f  y %.2f  z %.2f  Drehung %.0f  Groesse %.2f   |   Hand+Messer: x %.2f  y %.2f  Groesse %.2f   |   Arm %.2f",
							KnifeTuning.knifeDx, KnifeTuning.knifeDy, KnifeTuning.knifeDz, KnifeTuning.knifeRot,
							KnifeTuning.knifeScale, KnifeTuning.baseDx, KnifeTuning.baseDy, KnifeTuning.baseScale,
							KnifeTuning.armScale)),
							false);
				}
			}

			// H drücken = Dauer-Trick an: Ring-Spin, Wurf, Fangen - immer wieder,
			// bis du ein Item in der Hotbar wählst (dann verschwindet das Messer) oder H erneut drückst.
			while (flipKey.consumeClick()) {
				KnifeState.toggleAutoFlip();
			}
			if (KnifeState.isAutoFlip() && KnifeState.isDrawn()) {
				if (KnifeState.startFlip()) {
					play(client, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6f);
				}
			}
		});
	}

	// Zwei Varianten, damit es egal ist, ob die Sound-Konstante ein SoundEvent oder ein Holder ist.
	private static void play(Minecraft client, SoundEvent sound, float pitch) {
		client.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.6f));
	}

	private static void play(Minecraft client, Holder<SoundEvent> sound, float pitch) {
		play(client, sound.value(), pitch);
	}
}
