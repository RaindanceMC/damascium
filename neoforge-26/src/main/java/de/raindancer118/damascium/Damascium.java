package de.raindancer118.damascium;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * NeoForge wants a class per mod. Everything happens in the mixins, this only adds the button in the list of mods. Our settings are at the
 * end of Minecraft's own.
 */
@Mod(value = "damascium", dist = Dist.CLIENT)
public final class Damascium {
	public Damascium(ModContainer mod) {
		mod.registerExtensionPoint(IConfigScreenFactory.class, (container, from) -> {
			var game = Minecraft.getInstance();
			return new VideoSettingsScreen(from, game, game.options);
		});
	}
}
