package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.ArrayUtils;

/** Keys for shader packs. They lie where Iris has them. */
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
	public static void name(Map<String, String> texts) {
		ALL.forEach(key -> texts.putIfAbsent(key.getName(), Words.of(key.getName())));
	}

	/** While no screen is open */
	public static void handle(Minecraft game) {
		var packs = PackFolder.packs;
		while (RELOAD.consumeClick()) {
			if (packs != null && !packs.selected().isEmpty()) {
				packs.reload();
				tell(game, Words.of("note.reloaded", PackFolder.label(packs.selected())));
			}
		}
		while (TOGGLE.consumeClick()) {
			if (packs != null) {
				var next = packs.selected().isEmpty() ? packs.last() : "";
				if (next.isEmpty() && packs.selected().isEmpty()) {
					game.setScreen(new SettingsScreen(null).atPacks());
				} else {
					packs.select(next);
					tell(game, next.isEmpty() ? Words.of("note.shadersOff") : PackFolder.label(next));
				}
			}
		}
		while (OPEN.consumeClick()) {
			if (packs != null) {
				game.setScreen(new SettingsScreen(null).atPacks());
			}
		}
	}

	private static void tell(Minecraft game, String text) {
		game.gui.setOverlayMessage(Component.literal(text), false);
	}
}
