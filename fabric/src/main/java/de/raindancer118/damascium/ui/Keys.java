package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.ArrayUtils;

/** Keys for shader packs: load the pack again, turn it on and off, open its settings. They lie where players of Iris expect them. */
public final class Keys {
	private static final KeyMapping RELOAD = key("reloadShaders", InputConstants.KEY_R);
	private static final KeyMapping TOGGLE = key("toggleShaders", InputConstants.KEY_K);
	private static final KeyMapping OPEN = key("openShaders", InputConstants.KEY_O);
	private static final List<KeyMapping> ALL = List.of(RELOAD, TOGGLE, OPEN);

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

	/** Called while no screen is open. As long as nobody can draw with packs, the keys do nothing. */
	public static void handle(Minecraft game) {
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
