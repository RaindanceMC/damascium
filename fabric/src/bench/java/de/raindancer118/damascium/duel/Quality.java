package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.PresetOptions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;

/**
 * What a worse picture saves: plays the same place with one option after the other changed, inside of one launch.
 * {@code -Dduel.quality=leaves,near50} names the options, {@code all} takes each of them. Between them stands the default, so that a
 * computer getting warm or busy shows.
 */
final class Quality {
	/** @param meshes whether the terrain has to be built again */
	record Choice(String name, boolean meshes, Runnable change) {
		void apply() {
			reset();
			change.run();
		}
	}

	private static final List<Choice> ALL = List.of(
			new Choice("leaves8", false, () -> Settings.get().leafDistance = 8),
			new Choice("leaves4", false, () -> Settings.get().leafDistance = 4),
			new Choice("leaves", false, () -> Settings.get().leafDistance = 0),
			new Choice("shaders75", false, () -> Settings.get().shaderResolution = 75),
			new Choice("shaders65", false, () -> Settings.get().shaderResolution = 65),
			new Choice("shaders50", false, () -> Settings.get().shaderResolution = 50),
			new Choice("near50", false, () -> Settings.get().nearbyThings = 50),
			new Choice("near25", false, () -> Settings.get().nearbyThings = 25),
			new Choice("norain", false, () -> Settings.get().rain = false),
			new Choice("noparticles", false, () -> Settings.get().anyParticles = false),
			new Choice("nodecorations", false, () -> Settings.get().itemFrames = Settings.get().paintings = false),
			// Minecraft's own
			new Choice("flatlight", true, () -> Minecraft.getInstance().options.ambientOcclusion().set(false)),
			new Choice("noblend", true, () -> Minecraft.getInstance().options.biomeBlendRadius().set(0)),
			new Choice("noclouds", false, () -> Minecraft.getInstance().options.cloudStatus().set(CloudStatus.OFF)),
			new Choice("noshadows", false, () -> Minecraft.getInstance().options.entityShadows().set(false)),
			new Choice("fast", true, () -> Minecraft.getInstance().options.graphicsMode().set(GraphicsStatus.FAST)));
	static final List<Choice> CHOICES = choices();

	private Quality() {}

	private static List<Choice> choices() {
		var wanted = System.getProperty("duel.quality", "");
		var choices = new ArrayList<Choice>();
		if (wanted.isEmpty()) {
			return choices;
		}
		var names = Arrays.asList(wanted.split(","));
		for (int round = 0; round < Integer.getInteger("duel.rounds", 2); round++) {
			boolean meshes = false;
			for (var choice : ALL) {
				if (wanted.equals("all") || names.contains(choice.name)) {
					choices.add(new Choice("default", meshes, () -> {}));
					choices.add(choice);
					meshes = choice.meshes;
				}
			}
		}
		return choices;
	}

	private static void reset() {
		PresetOptions.apply(Preset.MINECRAFT, Settings.get());
		var options = Minecraft.getInstance().options;
		options.ambientOcclusion().set(true);
		options.biomeBlendRadius().set(2);
		options.cloudStatus().set(CloudStatus.FANCY);
		options.entityShadows().set(true);
		options.graphicsMode().set(GraphicsStatus.FANCY);
	}
}
