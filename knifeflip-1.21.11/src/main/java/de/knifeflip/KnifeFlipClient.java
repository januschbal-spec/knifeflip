package de.knifeflip;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class KnifeFlipClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("knifeflip", "keys"));

		// Beide Tasten lassen sich unter Optionen > Steuerung > "Knife Flip" ändern.
		KeyMapping drawKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.knifeflip.draw", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
		KeyMapping flipKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.knifeflip.flip", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

		// Schweif (kurze Linien hinter dem Messer)
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("knifeflip", "streaks"), KnifeStreaks::render);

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

			while (drawKey.consumeClick()) {
				if (KnifeState.isDrawn()) {
					KnifeState.setDrawn(false);
					play(client, SoundEvents.ARMOR_EQUIP_CHAIN, 1.2f);
				} else if (client.player.getMainHandItem().isEmpty()) {
					KnifeState.setDrawn(true);
					play(client, SoundEvents.ARMOR_EQUIP_IRON, 1.5f);
				}
			}

			// H drücken = Dauer-Flip an: Das Messer spinnt immer weiter abwechselnd links und rechts,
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
