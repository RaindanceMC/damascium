package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import de.raindancer118.damascium.Extras;
import de.raindancer118.damascium.helpers.ChatLines;
import de.raindancer118.damascium.helpers.NightEyes;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.ArrayUtils;

/** Keys to zoom, for photos, for all extras, to see in the dark and for signs on redstone. */
public final class Keys {
	/** Most zooms have C, but Minecraft saves hotbars with it and only hears one of two mappings with the same key. */
	private static final KeyMapping ZOOM = key("zoom", InputConstants.KEY_Z);
	private static final KeyMapping PHOTO = key("photo", InputConstants.KEY_F7);
	private static final KeyMapping EXTRAS = key("toggleExtras", InputConstants.KEY_F8);
	private static final KeyMapping NIGHT_EYES = key("nightEyes", InputConstants.KEY_N);
	private static final KeyMapping SIGNS = key("redstoneSigns", InputConstants.KEY_F9);
	private static final List<KeyMapping> ALL = List.of(ZOOM, PHOTO, EXTRAS, NIGHT_EYES, SIGNS);

	private Keys() {}

	private static KeyMapping key(String name, int key) {
		return new KeyMapping("key.damascium." + name, key, KeyMapping.Category.MISC);
	}

	/**
	 * @param keys all that the options know
	 * @return the same with ours
	 */
	public static KeyMapping[] addTo(KeyMapping[] keys) {
		return ArrayUtils.contains(keys, ZOOM) ? keys : ArrayUtils.addAll(keys, ALL.toArray(KeyMapping[]::new));
	}

	/** Minecraft only reads language files of mods if Fabric API is there. */
	public static void addNames(Map<String, String> texts) {
		ALL.forEach(key -> texts.putIfAbsent(key.getName(), Words.of(key.getName())));
	}

	public static boolean isZooming() {
		return ZOOM.isDown();
	}

	/** @return whether this is the key that opens the photo mode */
	static boolean isPhoto(KeyEvent key) {
		return PHOTO.matches(key);
	}

	/** Called while no screen is open. */
	public static void handle(Minecraft game) {
		while (PHOTO.consumeClick()) {
			Game.show(game, new PhotoScreen());
		}
		var settings = Settings.get();
		while (EXTRAS.consumeClick()) {
			boolean isOn = !Extras.isAnyOn(settings);
			turnExtras(isOn);
			settings.save();
			showMessage(game, Words.of(isOn ? "note.extrasOn" : "note.extrasOff"));
		}
		while (NIGHT_EYES.consumeClick()) {
			NightEyes.turn(settings);
			settings.save();
			showMessage(game, settings.nightEyes == 0 ? Words.of("note.nightEyesOff") : Words.of("note.nightEyes", settings.nightEyes));
		}
		while (SIGNS.consumeClick()) {
			settings.redstoneSigns = !settings.redstoneSigns;
			settings.save();
			BlockLooks.update();
			showMessage(game, Words.of(settings.redstoneSigns ? "note.signsOn" : "note.signsOff"));
		}
	}

	/** Off and on again, with the same mix. */
	static void turnExtras(boolean isOn) {
		var settings = Settings.get();
		int times = settings.chatTimes;
		if (isOn) {
			Extras.bringBack(settings);
		} else {
			Extras.turnOff(settings);
		}
		extrasChanged(settings, times);
	}

	/** @param chatTimes what that setting was before */
	static void extrasChanged(Settings settings, int chatTimes) {
		BlockLooks.update();
		if (settings.chatTimes != chatTimes) {
			ChatLines.renew();
		}
	}

	private static void showMessage(Minecraft game, String text) {
		game.gui.hud.setOverlayMessage(Component.literal(text), false);
	}
}
