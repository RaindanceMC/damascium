package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.Window;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import de.raindancer118.damascium.models.Shapes;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.ReplacedShaders;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Preparation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Which settings there are and where they stand.
 *
 * @param note beside the name of the page, or below it if it is long, may be empty
 */
record Pages(String name, String note, Icon icon, List<List<Option<?>>> groups) {
	private Pages(String name, Icon icon, List<List<Option<?>>> groups) {
		this(name, "", icon, groups);
	}

	private static final int BEACON_STEP = 16;
	/** In the order of ColorSpace */
	private static final List<String> COLOR_SPACES = List.of("sRGB", "DCI-P3", "Display P3", "Rec. 2020", "Adobe RGB");
	/** The end of the slider, for no limit */
	private static final int HIGHEST_BEACON = 528;

	private static Option<?> own(String key, Supplier<Boolean> get, Consumer<Boolean> set) {
		return new Option.Toggle(Words.of("option." + key), About.of(key), get, set);
	}

	private static Option<?> own(String key, int least, int most, int step, Function<Integer, String> label, Supplier<Integer> get,
			Consumer<Integer> set) {
		return new Option.Range(Words.of("option." + key), About.of(key), least, most, step, false, label, get, set);
	}

	private static String name(Preset preset) {
		return Words.of(preset.equals(Preset.MINECRAFT) ? "preset.minecraft"
				: preset.equals(Preset.BALANCED) ? "preset.balanced"
						: preset.equals(Preset.FASTEST) ? "preset.fastest"
								: "preset.own");
	}

	private static Pages speed(Settings own) {
		return new Pages(Words.of("page.speed"), Words.of("note.quality"), Icon.SPEED, List.of(
				List.of(
						new Option.Pick<>(Words.of("option.preset"), About.of("preset"),
								List.of(Preset.MINECRAFT, Preset.BALANCED, Preset.FASTEST), Pages::name, () -> Preset.of(own),
								preset -> preset.apply(own))),
				List.of(own("leafDistance", 0, Preset.EVERYWHERE, 1,
						n -> n == 0 ? Words.of("value.nowhere")
								: n == Preset.EVERYWHERE ? Words.of("value.everywhere") : Words.of("unit.chunks", n),
						() -> own.leafDistance, n -> own.leafDistance = n),
						own("shaderResolution", 50, 100, 5, n -> n + " %", () -> own.shaderResolution, n -> own.shaderResolution = n),
						own("shadowDistance", 0, Preset.EVERYWHERE, 1,
								n -> n == 0 ? Words.of("value.off")
										: n == Preset.EVERYWHERE ? Words.of("value.pack") : Words.of("unit.chunks", n),
								() -> own.shadowDistance, n -> own.shadowDistance = n),
						own("nearbyThings", 25, 100, 5, n -> n + " %", () -> own.nearbyThings, n -> own.nearbyThings = n))));
	}

	/** What the picture can do without. */
	private static Pages details(Settings own, Runnable rebuild) {
		return new Pages(Words.of("page.details"), Words.of("note.quality"), Icon.DETAILS, List.of(
				List.of(
						own("sky", () -> own.sky, value -> own.sky = value),
						own("sun", () -> own.sun, value -> own.sun = value),
						own("moon", () -> own.moon, value -> own.moon = value),
						own("stars", () -> own.stars, value -> own.stars = value),
						own("rain", () -> own.rain, value -> own.rain = value),
						own("fog", () -> own.fog, value -> own.fog = value),
						own("fogStart", 0, 100, 5, n -> n + " %", () -> own.fogStart, n -> own.fogStart = n),
						own("vignette", () -> own.vignette, value -> own.vignette = value)),
				List.of(
						own("skyColors", () -> own.skyColors, value -> own.skyColors = value),
						own("biomeColors", () -> own.biomeColors, value -> {
							own.biomeColors = value;
							rebuild.run();
						})),
				List.of(
						own("itemFrames", () -> own.itemFrames, value -> own.itemFrames = value),
						own("paintings", () -> own.paintings, value -> own.paintings = value),
						own("armorStands", () -> own.armorStands, value -> own.armorStands = value),
						own("beaconBeams", () -> own.beaconBeams, value -> own.beaconBeams = value),
						own("beaconHeight", BEACON_STEP, HIGHEST_BEACON, BEACON_STEP,
								n -> n == HIGHEST_BEACON ? Words.of("unit.unlimited") : Words.of("unit.blocks", n),
								() -> own.beaconHeight == 0 ? HIGHEST_BEACON : own.beaconHeight,
								n -> own.beaconHeight = n == HIGHEST_BEACON ? 0 : n),
						own("enchantingBooks", () -> own.enchantingBooks, value -> own.enchantingBooks = value),
						own("movingPistons", () -> own.movingPistons, value -> own.movingPistons = value)),
				List.of(own("playerNames", () -> own.playerNames, value -> own.playerNames = value),
						own("itemFrameNames", () -> own.itemFrameNames, value -> own.itemFrameNames = value))));
	}

	/** @param amount Minecraft's own option for particles */
	private static Pages motion(Settings own, Option<?> amount) {
		var kinds = BuiltInRegistries.PARTICLE_TYPE.keySet().stream().map(ResourceLocation::toString)
				.<Option<?>>map(kind -> new Option.Toggle(title(kind), About.NOTHING, () -> !Details.isHidden(kind),
						value -> Details.hide(kind, !value)))
				.sorted(Comparator.comparing(Option::name)).toList();
		return new Pages(Words.of("page.motion"), Words.of("note.quality"), Icon.PLAY, List.of(
				List.of(
						own("animations", () -> own.animations, value -> own.animations = value),
						own("movingWater", () -> own.movingWater, value -> own.movingWater = value),
						own("movingLava", () -> own.movingLava, value -> own.movingLava = value),
						own("movingFire", () -> own.movingFire, value -> own.movingFire = value),
						own("movingPortals", () -> own.movingPortals, value -> own.movingPortals = value),
						own("movingSculk", () -> own.movingSculk, value -> own.movingSculk = value),
						own("movingBlocks", () -> own.movingBlocks, value -> own.movingBlocks = value)),
				List.of(
						amount,
						own("anyParticles", () -> own.anyParticles, value -> own.anyParticles = value),
						own("breakingBlocks", () -> own.breakingBlocks, value -> own.breakingBlocks = value),
						own("brokenBlocks", () -> own.brokenBlocks, value -> own.brokenBlocks = value),
						own("rainSplashes", () -> own.rainSplashes, value -> own.rainSplashes = value)),
				kinds));
	}

	/** What is there for fun. */
	private static Pages extras(Settings own) {
		return new Pages(Words.of("page.extras"), Icon.EXTRAS, List.of(List.of(
				own("christmasChests", 0, 2, 1, n -> Words.of(List.of("value.christmas", "value.always", "value.never").get(n)),
						() -> own.christmasChests, n -> {
							own.christmasChests = n;
							StaticBlockEntities.invalidate();
						}),
				own("entityModels", () -> own.entityModels, value -> {
					own.entityModels = value;
					Shapes.reload(Minecraft.getInstance());
				}))));
	}

	/**
	 * @param kind like minecraft:cherry_leaves.
	 * @return like Cherry leaves, with the mod behind it if it comes from one
	 */
	static String title(String kind) {
		int colon = kind.indexOf(':');
		var words = kind.substring(colon + 1).replace('_', ' ').replace('/', ' ');
		var title = words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
		return kind.startsWith("minecraft:") ? title : title + " (" + kind.substring(0, colon) + ")";
	}

	/** What Minecraft has no option for at all. */
	private static List<Option<?>> notes(Settings own) {
		return List.of(
				own("advancementNotes", () -> own.advancementNotes, value -> own.advancementNotes = value),
				own("recipeNotes", () -> own.recipeNotes, value -> own.recipeNotes = value),
				own("systemNotes", () -> own.systemNotes, value -> own.systemNotes = value),
				own("tutorialNotes", () -> own.tutorialNotes, value -> own.tutorialNotes = value));
	}

	private static List<Option<?>> corner(Settings own) {
		return List.of(
				new Option.Pick<>(Words.of("option.frameRate"), About.NOTHING, List.of(0, 1, 2),
						n -> Words.of(List.of("value.off", "value.on", "value.slowest").get(n)), () -> own.frameRate,
						n -> own.frameRate = n),
				own("coordinates", () -> own.coordinates, value -> own.coordinates = value),
				own("corner", 0, 3, 1,
						n -> Words.of(List.of("value.topLeft", "value.topRight", "value.bottomLeft", "value.bottomRight").get(n)),
						() -> own.corner, n -> own.corner = n),
				own("cornerShade", () -> own.cornerShade, value -> own.cornerShade = value));
	}

	private static Option<?> vsync(OptionInstance<Boolean> option, Settings own, Window window) {
		return new Option.Pick<>(Option.name(option), About.of("vsync"), List.of(0, 1, 2),
				n -> Words.of(List.of("value.off", "value.on", "value.adaptive").get(n)),
				() -> !option.get() ? 0 : own.adaptiveSync ? 2 : 1, n -> {
					own.adaptiveSync = n == 2;
					option.set(n > 0);
					window.updateVsync(n > 0);
				});
	}

	/** Belongs to the graphics in Minecraft, and can be chosen by itself here. */
	private static Option<?> likeGraphics(String key, Supplier<Integer> get, Consumer<Integer> set) {
		var about = new About(key, "", n -> Effect.of(key, n.equals(0) ? Minecraft.useFancyGraphics() ? 2 : 1 : n));
		return new Option.Pick<>(Words.of("option." + key), about, List.of(0, 1, 2),
				n -> n == 0 ? Words.of("value.graphics") : I18n.get(n == 1 ? "options.graphics.fast" : "options.graphics.fancy"), get, set);
	}

	private static String percent(double share) {
		return Math.round(share * 100) + " %";
	}

	/** Takes effect when the settings are closed, like in Minecraft. The monitor may go dark for a moment. */
	private static Option<?> resolution(Window window) {
		var monitor = window.findBestMonitor();
		int modes = monitor == null ? 0 : monitor.getModeCount();
		return new Option.Range(I18n.get("options.fullscreen.resolution"), About.of("resolution"), -1, modes - 1, 1, false, n -> {
			if (n < 0) {
				return I18n.get("options.fullscreen.current");
			}
			var mode = monitor.getMode(n);
			return mode.getWidth() + " × " + mode.getHeight() + ", " + mode.getRefreshRate() + " Hz";
		}, () -> window.getPreferredFullscreenVideoMode().map(mode -> monitor == null ? -1 : monitor.getVideoModeIndex(mode)).orElse(-1),
				n -> window.setPreferredFullscreenVideoMode(n < 0 ? Optional.empty() : Optional.of(monitor.getMode(n))));
	}

	/**
	 * @param settings shows what can be set in the chosen pack
	 * @param prepared which others are prepared
	 */
	private static Pages shaders(Settings own, ShaderPacks packs, Runnable settings, Runnable prepared) {
		var problem = packs.problem() == null ? "" : Words.of("note.problem", packs.problem().replaceAll("\\s+", " "));
		var choices = new ArrayList<Option<?>>();
		choices.add(new Option.Entry(Words.of("option.noShaders"), About.NOTHING, () -> "", "", packs::selected, packs::select));
		for (var name : packs.packs()) {
			var info = !problem.isEmpty() && name.equals(packs.selected()) ? problem : "";
			choices.add(new Option.Entry(PackFolder.label(name), About.only(info), () -> PackFolder.progress(name), name, packs::selected,
					packs::select));
		}
		var actions = new ArrayList<Option<?>>();
		if (!packs.selected().isEmpty()) {
			actions.add(new Option.Action(Words.of("option.packSettings"), About.of("packSettings"), Words.of("value.open"), settings));
		}
		actions.add(new Option.Action(Words.of("option.shaderFolder"), About.of("shaderFolder"), Words.of("value.open"), PackFolder::open));
		actions.add(
				new Option.Action(Words.of("option.reloadShaders"), About.of("reloadShaders"), Words.of("value.reload"), packs::reload));
		var others = new ArrayList<Option<?>>();
		others.add(own("prepareShaders", () -> own.prepareShaders, value -> {
			own.prepareShaders = value;
			Preparation.start();
		}));
		if (own.prepareShaders && packs.packs().size() > 1) {
			others.add(new Option.Action(Words.of("option.preparedPacks"), About.of("preparedPacks"), Words.of("value.choose"), prepared));
		}
		others.add(own("colorSpace", 0, COLOR_SPACES.size() - 1, 1, COLOR_SPACES::get, () -> own.colorSpace, n -> own.colorSpace = n));
		return new Pages(Words.of("page.shaders"), problem, Icon.SHADERS, List.of(choices, actions, others));
	}

	/** Which packs are prepared besides the chosen one */
	static Pages prepared(ShaderPacks packs) {
		return new Pages(Words.of("page.prepared"), "", Icon.SHADERS,
				List.of(packs.packs().stream().filter(name -> !name.equals(packs.selected()))
						.<Option<?>>map(name -> new Option.Toggle(PackFolder.label(name), About.NOTHING, () -> PackFolder.progress(name),
								() -> packs.isPrepared(name), on -> packs.prepare(name, on)))
						.toList()));
	}

	/** A world that does not fit the graphics card ends earlier than the player wants. */
	private static String chunks(int distance) {
		return distance > Engine.farthest() ? Words.of("unit.chunksHere", distance, Engine.farthest()) : Words.of("unit.chunks", distance);
	}

	private static Option.Range renderDistance(OptionInstance<Integer> option) {
		return new Option.Range(Option.name(option),
				new About("renderDistance", "", place -> Effect.of("renderDistance", Distance.at((Integer) place))), 0,
				Engine.isUsual() ? Distance.LAST : Distance.placeOf(Distance.MINECRAFTS_MOST), 1, true, place -> chunks(Distance.at(place)),
				() -> Distance.placeOf(option.get()), place -> option.set(Distance.at(place)));
	}

	private static List<Option<?>> screens(Settings own) {
		var screens = new ArrayList<Option<?>>(List.of(
				own("loadingScreen", () -> own.loadingScreen, value -> own.loadingScreen = value),
				own("titleScreen", () -> own.titleScreen, value -> own.titleScreen = value),
				own("worldScreens", () -> own.worldScreens, value -> own.worldScreens = value)));
		if (Preview.isPossible()) {
			screens.add(own("preview", SettingsScreen::isPreview, SettingsScreen::look));
		}
		return screens;
	}

	/**
	 * @param packSettings shows what can be set in the chosen shader pack
	 * @param prepared which others are prepared
	 */
	static List<Pages> all(Runnable packSettings, Runnable prepared) {
		var game = Minecraft.getInstance();
		var options = game.options;
		var own = Settings.get();
		var pages = new ArrayList<Pages>();
		pages.add(new Pages(Words.of("page.distance"), Icon.WORLD, List.of(
				List.of(
						renderDistance(options.renderDistance()),
						Option.range("simulationDistance", options.simulationDistance(), 5, 32, 1, true, n -> Words.of("unit.chunks", n)),
						new Option.Range(Option.name(options.entityDistanceScaling()), About.of("entityDistance"), 2, 20, 1, false,
								n -> percent(n / 4.0), () -> (int) Math.round(options.entityDistanceScaling().get() * 4),
								n -> options.entityDistanceScaling().set(n / 4.0))),
				List.of(Option.pick("clouds", options.cloudStatus(), value -> {}, CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY),
						own("cloudHeight", Settings.CLOUDS_OF_WORLD, 384, 8,
								n -> n == Settings.CLOUDS_OF_WORLD ? Words.of("value.world") : Words.of("unit.blocks", n),
								() -> own.cloudHeight, n -> own.cloudHeight = n)))));
		pages.add(new Pages(Words.of("page.quality"), Icon.QUALITY, List.of(
				List.of(
						Option.pick("graphics", options.graphicsMode(), value -> game.levelRenderer.allChanged(), GraphicsStatus.FAST,
								GraphicsStatus.FANCY, GraphicsStatus.FABULOUS),
						likeGraphics("leaves", () -> own.leaves, n -> {
							own.leaves = n;
							game.levelRenderer.allChanged();
						}),
						likeGraphics("rainReach", () -> own.rainReach, n -> own.rainReach = n),
						Option.toggle("smoothLight", options.ambientOcclusion()),
						Option.range("biomeBlend", options.biomeBlendRadius(), 0, 7, 1, true,
								n -> n == 0 ? Words.of("value.off") : (2 * n + 1) + " × " + (2 * n + 1)),
						new Option.Range(Option.name(options.mipmapLevels()), About.of("mipmaps"), 0, 4, 1, true,
								n -> n == 0 ? Words.of("value.off") : Integer.toString(n), options.mipmapLevels()::get, n -> {
									options.mipmapLevels().set(n);
									game.updateMaxMipLevel(n);
									game.delayTextureReload();
								}),
						Option.pick("chunkUpdates", options.prioritizeChunkUpdates(), value -> {}, PrioritizeChunkUpdates.NONE,
								PrioritizeChunkUpdates.PLAYER_AFFECTED, PrioritizeChunkUpdates.NEARBY)),
				List.of(Option.toggle("entityShadows", options.entityShadows())))));
		pages.add(details(own, game.levelRenderer::allChanged));
		pages.add(motion(own, Option.pick("particles", options.particles(), value -> {}, ParticleStatus.MINIMAL, ParticleStatus.DECREASED,
				ParticleStatus.ALL)));
		pages.add(extras(own));
		pages.add(speed(own));
		if (PackFolder.packs != null) {
			pages.add(shaders(own, PackFolder.packs, packSettings, prepared));
		}
		pages.add(new Pages(Words.of("page.display"), Icon.DISPLAY, List.of(
				List.of(
						Option.toggle("fullscreen", options.fullscreen()),
						resolution(game.getWindow()),
						vsync(options.enableVsync(), own, game.getWindow()),
						new Option.Range(Option.name(options.framerateLimit()), About.of("framerate"), 1, 26, 1, false,
								n -> n == 26 ? Words.of("unit.unlimited") : n * 10 + " FPS", () -> options.framerateLimit().get() / 10,
								n -> options.framerateLimit().set(n * 10)),
						new Option.Range(Option.name(options.gamma()), About.of("brightness"), 0, 100, 1, false, n -> n + " %",
								() -> (int) Math.round(options.gamma().get() * 100), n -> options.gamma().set(n / 100.0))),
				List.of(Option.range("guiScale", options.guiScale(), 0, game.getWindow().calculateScale(0, game.isEnforceUnicode()), 1,
						true, n -> n == 0 ? I18n.get("options.guiScale.auto") : Integer.toString(n)),
						Option.toggle("bobbing", options.bobView()),
						own("instantSneak", () -> own.instantSneak, value -> own.instantSneak = value),
						Option.pick("attackIndicator", options.attackIndicator(), value -> {}, AttackIndicatorStatus.OFF,
								AttackIndicatorStatus.CROSSHAIR, AttackIndicatorStatus.HOTBAR),
						Option.toggle("autosave", options.showAutosaveIndicator()),
						own("calmDebug", () -> own.calmDebug, value -> own.calmDebug = value)),
				corner(own), notes(own))));
		pages.add(new Pages("Damascium", ReplacedShaders.terrain() ? Words.of("note.replaced") : "", Icon.DAMASCIUM, List.of(
				List.of(
						own("renderer", () -> own.renderer, value -> {
							own.renderer = value;
							game.levelRenderer.allChanged();
						}),
						own("hiddenMobs", () -> own.hiddenMobs, value -> own.hiddenMobs = value),
						own("threads", 0, Runtime.getRuntime().availableProcessors(), 1,
								n -> n == 0 ? Words.of("value.automatic") : Integer.toString(n), () -> own.threads, n -> own.threads = n),
						own("framesAhead", 0, 5, 1, n -> n == 0 ? Words.of("value.automatic") : Integer.toString(n), () -> own.framesAhead,
								n -> own.framesAhead = n),
						own("batching", () -> own.batching, value -> own.batching = value),
						own("memory", () -> own.memory, value -> own.memory = value)),
				screens(own))));
		return pages;
	}
}
