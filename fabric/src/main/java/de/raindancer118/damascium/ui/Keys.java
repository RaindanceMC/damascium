package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import de.raindancer118.damascium.Extras;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import de.raindancer118.damascium.helpers.ChatLines;
import de.raindancer118.damascium.helpers.NightEyes;
import de.raindancer118.damascium.looks.BlockLooks;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.ArrayUtils;

/**
 * Keys to load a shader pack again, to turn it on and off and to open its settings, where players of Iris expect them, one to zoom, one for
 * photos, one for all extras, one to see in the dark and one for signs on redstone.
 */
public final class Keys {
	private static final KeyMapping RELOAD = key("reloadShaders", InputConstants.KEY_R);
	private static final KeyMapping TOGGLE = key("toggleShaders", InputConstants.KEY_K);
	private static final KeyMapping OPEN = key("openShaders", InputConstants.KEY_O);
	/** Most zooms have C, but Minecraft saves hotbars with it and only hears one of two mappings with the same key. */
	private static final KeyMapping ZOOM = key("zoom", InputConstants.KEY_Z);
	private static final KeyMapping PHOTO = key("photo", InputConstants.KEY_F7);
	private static final KeyMapping EXTRAS = key("toggleExtras", InputConstants.KEY_F8);
	private static final KeyMapping NIGHT_EYES = key("nightEyes", InputConstants.KEY_N);
	private static final KeyMapping SIGNS = key("redstoneSigns", InputConstants.KEY_F9);
	private static final List<KeyMapping> ALL = List.of(RELOAD, TOGGLE, OPEN, ZOOM, PHOTO, EXTRAS, NIGHT_EYES, SIGNS);

	private Keys() {}

	private static KeyMapping key(String name, int key) {
		return new KeyMapping("key.damascium." + name, key, KeyMapping.CATEGORY_MISC);
	}

	/**
	 * @param keys all that the options know
	 * @return the same with ours
	 */
	public static KeyMapping[] addTo(KeyMapping[] keys) {
		return ArrayUtils.contains(keys, RELOAD) ? keys : ArrayUtils.addAll(keys, ALL.toArray(KeyMapping[]::new));
	}

	/** Minecraft only reads language files of mods if Fabric API is there. */
	public static void addNames(Map<String, String> texts) {
		ALL.forEach(key -> texts.putIfAbsent(key.getName(), Words.of(key.getName())));
	}

	public static boolean isZooming() {
		return ZOOM.isDown();
	}

	/** @return whether this is the key that opens the photo mode */
	static boolean isPhoto(int key, int scan) {
		return PHOTO.matches(key, scan);
	}

	/** Called while no screen is open. As long as nobody can draw with packs, those for them do nothing. */
	public static void handle(Minecraft game) {
		while (PHOTO.consumeClick()) {
			game.setScreen(new PhotoScreen());
		}
		var settings = Settings.get();
		while (EXTRAS.consumeClick()) {
			boolean isOn = !Extras.isAnyOn(settings);
			turnExtras(isOn);
			settings.save();
			var hint = Pages.noteOnLiving(settings);
			showMessage(game, !hint.isEmpty() ? hint : Words.of(isOn ? "note.extrasOn" : "note.extrasOff"));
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
		var packs = PackFolder.packs;
		while (RELOAD.consumeClick()) {
			if (packs != null && !packs.selected().isEmpty()) {
				packs.reload();
				showMessage(game, Words.of("note.reloaded", PackFolder.label(packs.selected())));
			}
		}
		while (TOGGLE.consumeClick()) {
			if (packs != null) {
				toggle(game, packs);
			}
		}
		while (OPEN.consumeClick()) {
			if (packs != null) {
				openSettings(game);
			}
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
		StaticBlockEntities.invalidate();
		BlockLooks.update();
		if (settings.chatTimes != chatTimes) {
			ChatLines.renew();
		}
	}

	/** Turns the pack off or the last one on. Who never had one may choose. */
	private static void toggle(Minecraft game, ShaderPacks packs) {
		if (!packs.selected().isEmpty()) {
			packs.select("");
			showMessage(game, Words.of("note.shadersOff"));
		} else if (!packs.last().isEmpty()) {
			var pack = packs.last();
			packs.select(pack);
			showMessage(game, PackFolder.label(pack));
		} else {
			openSettings(game);
		}
	}

	private static void openSettings(Minecraft game) {
		game.setScreen(new SettingsScreen(null).startAtPacks());
	}

	private static void showMessage(Minecraft game, String text) {
		game.gui.setOverlayMessage(Component.literal(text), false);
	}
}
