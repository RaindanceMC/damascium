package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.Window;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Replaced;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.resources.language.I18n;

/**
 * Which settings there are and where they stand.
 *
 * @param note below the name of the page, may be empty
 * @param explained whether every option shows what it does without being pointed at
 */
record Pages(String name, String note, boolean explained, Icon icon, List<List<Option<?>>> groups) {
	private Pages(String name, Icon icon, List<List<Option<?>>> groups) {
		this(name, "", false, icon, groups);
	}

	private static Option<?> own(String key, Supplier<Boolean> get, Consumer<Boolean> set) {
		return new Option.Toggle(Words.of("option." + key), Words.of("info." + key), get, set);
	}

	private static Option<?> own(String key, int least, int most, int step, Function<Integer, String> label, Supplier<Integer> get, Consumer<Integer> set) {
		return new Option.Range(Words.of("option." + key), Words.of("info." + key), least, most, step, false, label, get, set);
	}

	private static String name(Preset preset) {
		return Words.of(preset.equals(Preset.MINECRAFT) ? "preset.minecraft" : preset.equals(Preset.BALANCED) ? "preset.balanced" : preset.equals(Preset.FASTEST) ? "preset.fastest"
			: "preset.own");
	}

	/** Everything that looks worse than Minecraft is here and nowhere else. */
	private static Pages speed(Settings own) {
		return new Pages(Words.of("page.speed"), Words.of("note.speed"), true, Icon.SPEED, List.of(
			List.of(
				new Option.Pick<>(Words.of("option.preset"), Words.of("info.preset"), List.of(Preset.MINECRAFT, Preset.BALANCED, Preset.FASTEST), Pages::name, () -> Preset.of(own),
					preset -> preset.apply(own))),
			List.of(
				own("leafDistance", 0, Preset.EVERYWHERE, 1, n -> n == 0 ? Words.of("value.nowhere") : n == Preset.EVERYWHERE ? Words.of("value.everywhere") : Words.of("unit.chunks", n),
					() -> own.leafDistance, n -> own.leafDistance = n),
				own("shaderResolution", 50, 100, 5, n -> n + " %", () -> own.shaderResolution, n -> own.shaderResolution = n),
				own("nearbyThings", 25, 100, 5, n -> n + " %", () -> own.nearbyThings, n -> own.nearbyThings = n)),
			List.of(
				own("rain", () -> own.rain, value -> own.rain = value),
				own("anyParticles", () -> own.anyParticles, value -> own.anyParticles = value),
				own("decorations", () -> own.decorations, value -> own.decorations = value))));
	}

	private static String percent(double share) {
		return Math.round(share * 100) + " %";
	}

	/** Takes effect when the settings are closed, like in Minecraft. The monitor may go dark for a moment. */
	private static Option<?> resolution(Window window) {
		var monitor = window.findBestMonitor();
		int modes = monitor == null ? 0 : monitor.getModeCount();
		return new Option.Range(I18n.get("options.fullscreen.resolution"), Words.of("info.resolution"), -1, modes - 1, 1, false, n -> {
			if (n < 0) {
				return I18n.get("options.fullscreen.current");
			}
			var mode = monitor.getMode(n);
			return mode.getWidth() + " × " + mode.getHeight() + ", " + mode.getRefreshRate() + " Hz";
		}, () -> window.getPreferredFullscreenVideoMode().map(mode -> monitor == null ? -1 : monitor.getVideoModeIndex(mode)).orElse(-1),
			n -> window.setPreferredFullscreenVideoMode(n < 0 ? Optional.empty() : Optional.of(monitor.getMode(n))));
	}

	/** @param settings shows what can be set in the chosen pack */
	private static Pages shaders(Settings own, ShaderPacks packs, Runnable settings) {
		var problem = packs.problem() == null ? "" : Words.of("note.problem", packs.problem().replaceAll("\\s+", " "));
		var choices = new ArrayList<Option<?>>();
		choices.add(new Option.Entry(Words.of("option.noShaders"), Words.of("info.noShaders"), "", packs::selected, packs::select));
		for (var name : packs.packs()) {
			var info = !problem.isEmpty() && name.equals(packs.selected()) ? problem : Words.of("info.shaderPack", name);
			choices.add(new Option.Entry(PackFolder.label(name), info, name, packs::selected, packs::select));
		}
		var actions = new ArrayList<Option<?>>();
		if (!packs.selected().isEmpty()) {
			actions.add(new Option.Action(Words.of("option.packSettings"), Words.of("info.packSettings"), Words.of("value.open"), settings));
		}
		actions.add(new Option.Action(Words.of("option.shaderFolder"), Words.of("info.shaderFolder"), Words.of("value.open"), PackFolder::open));
		actions.add(new Option.Action(Words.of("option.reloadShaders"), Words.of("info.reloadShaders"), Words.of("value.reload"), packs::reload));
		return new Pages(Words.of("page.shaders"), problem, false, Icon.SHADERS, List.of(choices, actions,
			List.of(own("prepareShaders", () -> own.prepareShaders, value -> own.prepareShaders = value))));
	}

	/** @param packSettings shows what can be set in the chosen shader pack */
	static List<Pages> all(Runnable packSettings) {
		var game = Minecraft.getInstance();
		var options = game.options;
		var own = Settings.get();
		var pages = new ArrayList<Pages>();
		pages.add(new Pages(Words.of("page.distance"), Icon.WORLD, List.of(
			List.of(
				Option.range("renderDistance", options.renderDistance(), 2, 32, 1, true, n -> Words.of("unit.chunks", n)),
				Option.range("simulationDistance", options.simulationDistance(), 5, 32, 1, true, n -> Words.of("unit.chunks", n)),
				new Option.Range(options.entityDistanceScaling().toString(), Words.of("info.entityDistance"), 2, 20, 1, false, n -> percent(n / 4.0),
					() -> (int) Math.round(options.entityDistanceScaling().get() * 4), n -> options.entityDistanceScaling().set(n / 4.0))),
			List.of(
				Option.pick("clouds", options.cloudStatus(), value -> { }, CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY)))));
		pages.add(new Pages(Words.of("page.quality"), Icon.QUALITY, List.of(
			List.of(
				Option.pick("graphics", options.graphicsMode(), value -> game.levelRenderer.allChanged(), GraphicsStatus.FAST, GraphicsStatus.FANCY, GraphicsStatus.FABULOUS),
				Option.toggle("smoothLight", options.ambientOcclusion()),
				Option.range("biomeBlend", options.biomeBlendRadius(), 0, 7, 1, true, n -> n == 0 ? Words.of("value.off") : (2 * n + 1) + " × " + (2 * n + 1)),
				new Option.Range(options.mipmapLevels().toString(), Words.of("info.mipmaps"), 0, 4, 1, true,
					n -> n == 0 ? Words.of("value.off") : Integer.toString(n), options.mipmapLevels()::get, n -> {
						options.mipmapLevels().set(n);
						game.updateMaxMipLevel(n);
						game.delayTextureReload();
					}),
				Option.pick("chunkUpdates", options.prioritizeChunkUpdates(), value -> { }, PrioritizeChunkUpdates.NONE, PrioritizeChunkUpdates.PLAYER_AFFECTED,
					PrioritizeChunkUpdates.NEARBY)),
			List.of(
				Option.pick("particles", options.particles(), value -> { }, ParticleStatus.MINIMAL, ParticleStatus.DECREASED, ParticleStatus.ALL),
				Option.toggle("entityShadows", options.entityShadows())))));
		pages.add(speed(own));
		if (PackFolder.packs != null) {
			pages.add(shaders(own, PackFolder.packs, packSettings));
		}
		pages.add(new Pages(Words.of("page.display"), Icon.DISPLAY, List.of(
			List.of(
				Option.toggle("fullscreen", options.fullscreen()),
				resolution(game.getWindow()),
				Option.toggle("vsync", options.enableVsync()),
				new Option.Range(options.framerateLimit().toString(), Words.of("info.framerate"), 1, 26, 1, false,
					n -> n == 26 ? Words.of("unit.unlimited") : n * 10 + " FPS", () -> options.framerateLimit().get() / 10, n -> options.framerateLimit().set(n * 10)),
				new Option.Range(options.gamma().toString(), Words.of("info.brightness"), 0, 100, 1, false, n -> n + " %",
					() -> (int) Math.round(options.gamma().get() * 100), n -> options.gamma().set(n / 100.0))),
			List.of(
				Option.range("guiScale", options.guiScale(), 0, game.getWindow().calculateScale(0, game.isEnforceUnicode()), 1, true,
					n -> n == 0 ? I18n.get("options.guiScale.auto") : Integer.toString(n)),
				Option.toggle("bobbing", options.bobView()),
				Option.pick("attackIndicator", options.attackIndicator(), value -> { }, AttackIndicatorStatus.OFF, AttackIndicatorStatus.CROSSHAIR, AttackIndicatorStatus.HOTBAR),
				Option.toggle("autosave", options.showAutosaveIndicator())))));
		pages.add(new Pages("Damascium", Replaced.terrain() ? Words.of("note.replaced") : "", false, Icon.DAMASCIUM, List.of(
			List.of(
				own("renderer", () -> own.renderer, value -> {
					own.renderer = value;
					game.levelRenderer.allChanged();
				}),
				own("batching", () -> own.batching, value -> own.batching = value),
				own("memory", () -> own.memory, value -> own.memory = value)),
			List.of(
				own("loadingScreen", () -> own.loadingScreen, value -> own.loadingScreen = value),
				own("titleScreen", () -> own.titleScreen, value -> own.titleScreen = value),
				own("worldScreens", () -> own.worldScreens, value -> own.worldScreens = value)))));
		return pages;
	}
}
