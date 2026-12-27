package de.raindancer118.damascium.platform;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import de.raindancer118.damascium.ui.SettingsScreen;

/** The button in Mod Menu's list of mods. Nobody but that mod loads this class. NeoForge has a list of its own. */
public final class ModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SettingsScreen::new;
	}
}
