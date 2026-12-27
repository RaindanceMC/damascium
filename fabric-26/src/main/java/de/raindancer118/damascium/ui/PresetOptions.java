package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.horizon.Horizon;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

/** The options of Minecraft that belong to a {@link Preset}. */
public final class PresetOptions implements Preset.GameOptions {
	/** @param write makes a text out of a value, {@code read} the other way round */
	private record One<T>(String name, Supplier<T> get, Consumer<T> set, Function<T, String> write, Function<String, T> read) {
		One(String name, OptionInstance<T> option, Function<T, String> write, Function<String, T> read) {
			this(name, option::get, option::set, write, read);
		}

		String now() {
			return write.apply(get.get());
		}

		void put(String text) {
			var value = read.apply(text);
			if (!value.equals(get.get())) {
				set.accept(value);
			}
		}
	}

	/**
	 * Presets of Minecraft change more than we want to and become a mix of the player's own with the next change. So this is what they were
	 * once: leaves with holes, and exact transparency.
	 */
	private enum Graphics {
		FAST, FANCY, FABULOUS;

		static Graphics of(Options all) {
			return !all.cutoutLeaves().get() ? FAST : all.improvedTransparency().get() ? FABULOUS : FANCY;
		}

		void apply(Options all) {
			all.cutoutLeaves().set(this != FAST);
			all.improvedTransparency().set(this == FABULOUS);
		}
	}

	private final Map<String, One<?>> options = new TreeMap<>();

	PresetOptions(Options all) {
		for (var one : List.of(
				new One<>("mc.graphics", () -> Graphics.of(all), graphics -> graphics.apply(all), Enum::name, Graphics::valueOf),
				new One<>("mc.clouds", all.cloudStatus(), Enum::name, CloudStatus::valueOf),
				new One<>("mc.particles", all.particles(), Enum::name, ParticleStatus::valueOf),
				new One<>("mc.entityShadows", all.entityShadows(), Object::toString, Boolean::valueOf),
				new One<>("mc.biomeBlend", all.biomeBlendRadius(), Object::toString, Integer::valueOf),
				new One<>("mc.entityDistance", all.entityDistanceScaling(), Object::toString, Double::valueOf),
				new One<>("mc.renderDistance", all.renderDistance(), Object::toString, Integer::valueOf))) {
			options.put(one.name, one);
		}
	}

	public static Preset now(Settings settings) {
		return Preset.of(settings, new PresetOptions(Minecraft.getInstance().options));
	}

	/** Whether the player has changed something since a preset, or before one was chosen. */
	static boolean hasOwnMix(Settings settings) {
		return !settings.ownMix.isEmpty() || now(settings) == Preset.OWN;
	}

	/** Everything is built anew afterwards. */
	public static void apply(Preset preset, Settings settings) {
		var game = Minecraft.getInstance();
		int horizon = settings.horizon;
		int chatTimes = settings.chatTimes;
		preset.apply(settings, new PresetOptions(game.options));
		if (settings.horizon != horizon) {
			Horizon.restart();
		}
		Keys.extrasChanged(settings, chatTimes);
		game.options.save();
		Game.rebuild(game);
	}

	@Override
	public Map<String, String> now() {
		var now = new TreeMap<String, String>();
		options.forEach((name, one) -> now.put(name, one.now()));
		return now;
	}

	@Override
	public void put(String name, String value) {
		try {
			options.get(name).put(value);
		} catch (IllegalArgumentException nonsense) {
			// Somebody has edited the file by hand, the option keeps what it has
		}
	}
}
