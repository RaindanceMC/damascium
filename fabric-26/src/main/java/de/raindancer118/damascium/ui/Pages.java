package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.Window;
import de.raindancer118.damascium.Atmosphere;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Extras;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.ChatLines;
import de.raindancer118.damascium.helpers.Crosshair;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.Pipelines;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.preview.Preview;
import java.util.Arrays;
import de.raindancer118.damascium.shading.Shading;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.Util;

/**
 * One page of the settings. {@link #everyday} and {@link #advanced} are the places where a new setting goes: to the first if most players
 * would want to change it some day.
 *
 * @param note beside the name of the page, or below it if it is long, may be empty
 * @param groups of options that belong together, with a gap between them
 * @param isAdvanced whether it only shows up for those who ask for more
 */
record Pages(String name, String note, Icon icon, List<List<Option<?>>> groups, boolean isAdvanced) {
	/** Minecraft keeps the entity distance as a factor, the slider goes in quarters of it. */
	private static final int ENTITY_DISTANCE_PARTS = 4;
	private static final int BEACON_STEP_BLOCKS = 16;
	/** The end of the slider, for no limit. */
	private static final int MAX_BEACON_BLOCKS = 528;
	private static final int FRAMERATE_STEP = 10;
	/** The end of the slider, which Minecraft takes for no limit. */
	private static final int UNLIMITED_FRAMERATE = 26;
	/** Minecraft keeps the time that chunks take to appear in seconds. */
	private static final int FADE_PARTS = 20;
	/** In percent, of what belongs to the atmosphere. */
	private static final int MOST_STRENGTH = 150;
	private static final int STRENGTH_STEP = 10;

	private Pages(String name, Icon icon, List<List<Option<?>>> groups) {
		this(name, "", icon, groups);
	}

	Pages(String name, String note, Icon icon, List<List<Option<?>>> groups) {
		this(name, note, icon, groups, false);
	}

	private Pages asAdvanced() {
		return new Pages(name, note, icon, groups, true);
	}

	/**
	 * @param openPackSettings shows what can be set in the chosen shader pack
	 * @param openPrepared shows which others are prepared
	 */
	static List<Pages> all(Runnable openPackSettings, Runnable openPrepared) {
		return Stream.concat(everyday(openPackSettings).stream(), advanced(openPrepared).stream().map(Pages::asAdvanced)).toList();
	}

	private static List<Pages> everyday(Runnable openPackSettings) {
		var game = Minecraft.getInstance();
		var settings = Settings.get();
		var pages = new ArrayList<>(List.of(distance(game.options), quality(settings, game), atmosphere(settings), living(settings),
				display(settings, game), extras(settings), new Pages("Damascium", Icon.DAMASCIUM, List.of(screens(settings)))));
		if (PackFolder.packs != null) {
			pages.add(2, PackPages.everyday(settings, PackFolder.packs, openPackSettings));
		}
		if (Horizon.isPossible()) {
			pages.add(1, LandPages.everyday(settings));
		}
		return pages;
	}

	private static List<Pages> advanced(Runnable openPrepared) {
		var game = Minecraft.getInstance();
		var settings = Settings.get();
		var pages = new ArrayList<>(List.of(moreQuality(settings, game), details(settings, game), motion(settings), moreLiving(settings),
				new Pages(Words.of("page.display"), Icon.DISPLAY,
						List.of(screen(settings, game.options), corner(settings), notes(settings))),
				engine(settings, game)));
		if (PackFolder.packs != null) {
			pages.add(3, PackPages.advanced(settings, PackFolder.packs, openPrepared));
		}
		if (Horizon.isPossible()) {
			pages.add(0, LandPages.advanced(settings));
		}
		return pages;
	}

	private static Pages distance(Options options) {
		var note = whoIsMissing(Shading.isOn(), Platform.isLoaded("distanthorizons"));
		return new Pages(Words.of("page.distance"), note.isEmpty() ? "" : Words.of(note), Icon.WORLD, List.of(
				List.of(
						renderDistance(options.renderDistance()),
						Option.range("simulationDistance", options.simulationDistance(), 5, 32, 1, true, n -> Words.of("unit.chunks", n)),
						new Option.Range(Option.name(options.entityDistanceScaling()), About.of("entityDistance"), 2, 20, 1, false,
								n -> percent(n / (double) ENTITY_DISTANCE_PARTS),
								() -> (int) Math.round(options.entityDistanceScaling().get() * ENTITY_DISTANCE_PARTS),
								n -> options.entityDistanceScaling().set(n / (double) ENTITY_DISTANCE_PARTS))),
				List.of(
						Option.pick("clouds", options.cloudStatus(), value -> {}, CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY),
						Option.range("cloudRange", options.cloudRange(), 2, 128, 2, true, n -> Words.of("unit.chunks", n)))));
	}

	/** The slider counts the steps of {@link Distance}, not chunks. */
	private static Option.Range renderDistance(OptionInstance<Integer> option) {
		var about = new About("renderDistance", "", step -> Effect.of("renderDistance", Distance.at((Integer) step)));
		int last = Distance.LAST;
		while (option.values().validateValue(Distance.at(last)).isEmpty()) {
			last--;
		}
		return new Option.Range(Option.name(option), about, 0, last, 1, true, step -> chunks(Distance.at(step)),
				() -> Distance.placeOf(option.get()), step -> option.set(Distance.at(step)));
	}

	/** A world that does not fit the graphics card ends earlier than the player wants. */
	private static String chunks(int distance) {
		return distance > Engine.farthest() ? Words.of("unit.chunksHere", distance, Engine.farthest()) : Words.of("unit.chunks", distance);
	}

	private static Pages quality(Settings settings, Minecraft game) {
		var options = game.options;
		return new Pages(Words.of("page.quality"), Icon.QUALITY, List.of(
				presets(settings),
				List.of(
						Option.pick("graphics", options.graphicsPreset(), value -> {}, GraphicsPreset.FAST, GraphicsPreset.FANCY,
								GraphicsPreset.FABULOUS, GraphicsPreset.CUSTOM).named(Words.of("option.graphics")),
						explained("leaves", "options.cutoutLeaves.tooltip", options.cutoutLeaves()),
						Option.toggle("smoothLight", options.ambientOcclusion()),
						Option.range("biomeBlend", options.biomeBlendRadius(), 0, 7, 1, true,
								n -> n == 0 ? Words.of("value.off") : (2 * n + 1) + " × " + (2 * n + 1)),
						Option.toggle("entityShadows", options.entityShadows())),
				List.of(
						Option.pick("particles", options.particles(), value -> {}, ParticleStatus.MINIMAL, ParticleStatus.DECREASED,
								ParticleStatus.ALL),
						own("animations", () -> settings.animations, value -> settings.animations = value))));
	}

	private static Pages moreQuality(Settings settings, Minecraft game) {
		var options = game.options;
		return new Pages(Words.of("page.quality"), Icon.QUALITY, List.of(
				List.of(
						Option.range("rainReach", options.weatherRadius(), 3, 10, 1, false, n -> Words.of("unit.blocks", n)),
						own("cloudHeight", Settings.CLOUDS_OF_WORLD, 384, 8,
								n -> n == Settings.CLOUDS_OF_WORLD ? Words.of("value.world") : Words.of("unit.blocks", n),
								() -> settings.cloudHeight, n -> settings.cloudHeight = n),
						explained("improvedFog", "options.improvedFog.tooltip", options.improvedFog()),
						explained("improvedTransparency", "options.improvedTransparency.oitWithCloudsInFog.tooltip",
								options.improvedTransparency())),
				List.of(
						Option.range("mipmaps", options.mipmapLevels(), 0, 4, 1, true,
								n -> n == 0 ? Words.of("value.off") : Integer.toString(n), n -> reloadTextures(game)),
						Option.pick("textureFiltering", options.textureFiltering(), value -> reloadTextures(game),
								TextureFilteringMethod.NONE,
								TextureFilteringMethod.RGSS, TextureFilteringMethod.ANISOTROPIC),
						Option.range("anisotropy", options.maxAnisotropyBit(), 1, 3, 1, true, n -> (1 << n) + "×",
								n -> reloadTextures(game))),
				List.of(
						Option.pick("chunkUpdates", options.prioritizeChunkUpdates(), value -> {}, PrioritizeChunkUpdates.NONE,
								PrioritizeChunkUpdates.PLAYER_AFFECTED, PrioritizeChunkUpdates.NEARBY),
						new Option.Range(Option.name(options.chunkSectionFadeInTime()),
								explanation("chunkFade", "options.chunkFade.tooltip"), 0,
								2 * FADE_PARTS, 1, false,
								n -> n == 0 ? Words.of("value.off") : Words.hundredths(n / (double) FADE_PARTS) + " s",
								() -> (int) Math.round(options.chunkSectionFadeInTime().get() * FADE_PARTS),
								n -> options.chunkSectionFadeInTime().set(n / (double) FADE_PARTS)),
						Option.range("menuBlur", options.menuBackgroundBlurriness(), 0, 10, 1, false,
								n -> n == 0 ? Words.of("value.off") : Integer.toString(n)))));
	}

	private static void reloadTextures(Minecraft game) {
		game.updateMaxMipLevel(game.options.mipmapLevels().get());
		game.delayTextureReload();
	}

	/** Minecraft has a text for some of its options, and in every language. */
	private static About explanation(String key, String text) {
		return new About(key, I18n.get(text).replaceAll("\\s+", " "), value -> Effect.of(key, value));
	}

	private static Option<?> explained(String key, String text, OptionInstance<Boolean> option) {
		return new Option.Toggle(Option.name(option), explanation(key, text), option::get, option::set);
	}

	/** What the picture can do without. */
	private static Pages details(Settings settings, Minecraft game) {
		return new Pages(Words.of("page.details"), Words.of("note.quality"), Icon.DETAILS, List.of(
				List.of(
						own("leafDistance", 0, Preset.EVERYWHERE, 1, n -> chunksUpTo(n, "value.nowhere", "value.everywhere"),
								() -> settings.leafDistance, n -> settings.leafDistance = n),
						own("grassDistance", 0, Preset.EVERYWHERE, 1, n -> chunksUpTo(n, "value.nowhere", "value.everywhere"),
								() -> settings.grassDistance, n -> settings.grassDistance = n),
						own("nearbyThings", 25, 100, 5, n -> n + " %", () -> settings.nearbyThings, n -> settings.nearbyThings = n)),
				List.of(
						own("sky", () -> settings.sky, value -> settings.sky = value),
						own("sun", () -> settings.sun, value -> settings.sun = value),
						own("moon", () -> settings.moon, value -> settings.moon = value),
						own("stars", () -> settings.stars, value -> settings.stars = value),
						own("rain", () -> settings.rain, value -> settings.rain = value),
						own("fog", () -> settings.fog, value -> settings.fog = value),
						own("fogStart", 0, 100, 5, n -> n + " %", () -> settings.fogStart, n -> settings.fogStart = n),
						Option.toggle("vignette", game.options.vignette())),
				List.of(
						own("skyColors", () -> settings.skyColors, value -> settings.skyColors = value),
						own("biomeColors", () -> settings.biomeColors, value -> {
							settings.biomeColors = value;
							Game.rebuild(game);
						})),
				List.of(
						own("itemFrames", () -> settings.itemFrames, value -> settings.itemFrames = value),
						own("paintings", () -> settings.paintings, value -> settings.paintings = value),
						own("armorStands", () -> settings.armorStands, value -> settings.armorStands = value),
						own("beaconBeams", () -> settings.beaconBeams, value -> settings.beaconBeams = value),
						own("beaconHeight", BEACON_STEP_BLOCKS, MAX_BEACON_BLOCKS, BEACON_STEP_BLOCKS,
								n -> n == MAX_BEACON_BLOCKS ? Words.of("unit.unlimited") : Words.of("unit.blocks", n),
								() -> settings.beaconHeight == 0 ? MAX_BEACON_BLOCKS : settings.beaconHeight,
								n -> settings.beaconHeight = n == MAX_BEACON_BLOCKS ? 0 : n),
						own("enchantingBooks", () -> settings.enchantingBooks, value -> settings.enchantingBooks = value),
						own("movingPistons", () -> settings.movingPistons, value -> settings.movingPistons = value)),
				List.of(
						own("playerNames", () -> settings.playerNames, value -> settings.playerNames = value),
						own("itemFrameNames", () -> settings.itemFrameNames, value -> settings.itemFrameNames = value))));
	}

	/** What moves by itself, and every kind of particle there is. */
	private static Pages motion(Settings settings) {
		return new Pages(Words.of("page.motion"), Words.of("note.quality"), Icon.PLAY, List.of(
				List.of(
						own("movingWater", () -> settings.movingWater, value -> settings.movingWater = value),
						own("movingLava", () -> settings.movingLava, value -> settings.movingLava = value),
						own("movingFire", () -> settings.movingFire, value -> settings.movingFire = value),
						own("movingPortals", () -> settings.movingPortals, value -> settings.movingPortals = value),
						own("movingSculk", () -> settings.movingSculk, value -> settings.movingSculk = value),
						own("movingBlocks", () -> settings.movingBlocks, value -> settings.movingBlocks = value)),
				List.of(
						own("anyParticles", () -> settings.anyParticles, value -> settings.anyParticles = value),
						own("breakingBlocks", () -> settings.breakingBlocks, value -> settings.breakingBlocks = value),
						own("brokenBlocks", () -> settings.brokenBlocks, value -> settings.brokenBlocks = value),
						own("rainSplashes", () -> settings.rainSplashes, value -> settings.rainSplashes = value)),
				particleKinds()));
	}

	private static List<Option<?>> particleKinds() {
		return BuiltInRegistries.PARTICLE_TYPE.keySet().stream().map(Object::toString)
				.<Option<?>>map(kind -> new Option.Toggle(title(kind), About.NOTHING, () -> !Details.isHidden(kind),
						value -> Details.hide(kind, !value)))
				.sorted(Comparator.comparing(Option::name)).toList();
	}

	/**
	 * @param kind like minecraft:cherry_leaves
	 * @return like Cherry leaves, with the mod behind it if it comes from one
	 */
	private static String title(String kind) {
		int colon = kind.indexOf(':');
		var words = kind.substring(colon + 1).replace('_', ' ').replace('/', ' ');
		var title = words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
		return kind.startsWith("minecraft:") ? title : title + " (" + kind.substring(0, colon) + ")";
	}

	/** What is there for fun. */
	private static Pages extras(Settings settings) {
		return new Pages(Words.of("page.extras"), Icon.EXTRAS, List.of(
				List.of(own("allExtras", () -> Extras.isAnyOn(settings), Keys::turnExtras)),
				List.of(
						own("christmasChests", 0, 2, 1, oneOf("value.christmas", "value.always", "value.never"),
								() -> settings.christmasChests, n -> settings.christmasChests = n),
						own("entityModels", () -> settings.entityModels, value -> {
							settings.entityModels = value;
							Minecraft.getInstance().reloadResourcePacks();
						}),
						own("skinDepth", () -> settings.skinDepth, value -> settings.skinDepth = value),
						own("bendingCapes", () -> settings.bendingCapes, value -> settings.bendingCapes = value),
						own("smoothLids", () -> settings.smoothLids, value -> settings.smoothLids = value)),
				List.of(
						look("bushyLeaves", () -> settings.bushyLeaves, value -> settings.bushyLeaves = value),
						own("cropShape", 0, 2, 1, oneOf("value.minecraft", "value.fuller", "value.solid"), () -> settings.cropShape, n -> {
							settings.cropShape = n;
							BlockLooks.update();
						}),
						look("fullPetals", () -> settings.fullPetals, value -> settings.fullPetals = value),
						look("fluffyWool", () -> settings.fluffyWool, value -> settings.fluffyWool = value),
						look("redstoneSigns", () -> settings.redstoneSigns, value -> settings.redstoneSigns = value),
						own("flamesInView", 25, 100, 5, n -> n + " %", () -> settings.flamesInView, n -> settings.flamesInView = n)),
				List.of(
						own("cameraLean", 0, 200, 10, Pages::percentOrOff, () -> settings.cameraLean, n -> settings.cameraLean = n),
						own("softLanding", 0, 200, 10, Pages::percentOrOff, () -> settings.softLanding, n -> settings.softLanding = n),
						own("idleBreath", 0, 200, 10, Pages::percentOrOff, () -> settings.idleBreath, n -> settings.idleBreath = n)),
				List.of(
						own("zoom", () -> settings.zoom, value -> settings.zoom = value),
						own("lookedAt", () -> settings.lookedAt, value -> settings.lookedAt = value),
						own("gearState", () -> settings.gearState, value -> settings.gearState = value),
						own("effectTimes", () -> settings.effectTimes, value -> settings.effectTimes = value),
						own("pickedUp", () -> settings.pickedUp, value -> settings.pickedUp = value),
						own("lowHealth", 0, 100, 10, Pages::percentOrOff, () -> settings.lowHealth, n -> settings.lowHealth = n),
						own("tooltipPictures", () -> settings.tooltipPictures, value -> settings.tooltipPictures = value))));
	}

	/** Changes the shape of blocks, which are built again then. */
	private static Option<?> look(String key, Supplier<Boolean> get, Consumer<Boolean> set) {
		return own(key, get, set.andThen(value -> BlockLooks.update()));
	}

	/** The player's own mix is only among them if there is one, see {@link PresetOptions#hasOwnMix}. */
	private static List<Option<?>> presets(Settings settings) {
		return Stream.of(Preset.values())
				.filter(preset -> preset != Preset.OWN || PresetOptions.hasOwnMix(settings))
				.<Option<?>>map(preset -> new Option.Entry(Words.of("preset." + preset.name().toLowerCase(Locale.ROOT)),
						new About("preset", "", value -> Effect.of("preset", preset)), () -> "", preset.name(),
						() -> PresetOptions.now(settings).name(), name -> PresetOptions.apply(Preset.valueOf(name), settings)))
				.toList();
	}

	/** @param none what the start of the slider is called, like {@code all} for its end */
	static String chunksUpTo(int distance, String none, String all) {
		if (distance == 0) {
			return Words.of(none);
		}
		return distance == Preset.EVERYWHERE ? Words.of(all) : Words.of("unit.chunks", distance);
	}

	private static Pages atmosphere(Settings settings) {
		return new Pages(Words.of("page.atmosphere"), Shading.isOn() ? Words.of("note.packAtmosphere") : "", Icon.ATMOSPHERE, List.of(
				List.of(new Option.Pick<>(Words.of("option.atmosphere"), About.of("atmosphere"),
						List.of(Atmosphere.NONE, Atmosphere.SOFT, Atmosphere.FULL), Pages::nameOf, () -> Atmosphere.of(settings),
						atmosphere -> atmosphere.apply(settings))),
				List.of(
						strength("sunlight", () -> settings.sunlight, n -> settings.sunlight = n),
						strength("cloudShade", () -> settings.cloudShade, n -> settings.cloudShade = n),
						strength("sunHaze", () -> settings.sunHaze, n -> settings.sunHaze = n),
						own("heldLight", 0, 2, 1, oneOf("value.off", "value.inHands", "value.everything"), () -> settings.heldLight,
								n -> settings.heldLight = n)),
				List.of(
						strength("waterMirror", () -> settings.waterMirror, n -> settings.waterMirror = n),
						strength("waterWaves", () -> settings.waterWaves, n -> settings.waterWaves = n),
						strength("glowingSea", () -> settings.glowingSea, n -> settings.glowingSea = n)),
				List.of(strength("plantSway", () -> settings.plantSway, n -> settings.plantSway = n)),
				List.of(
						strength("bloom", () -> settings.bloom, n -> settings.bloom = n),
						strength("vividness", () -> settings.vividness, n -> settings.vividness = n)),
				List.of(
						own("auroras", 0, 2, 1, oneOf("value.off", "value.whereCold", "value.everywhere"), () -> settings.auroras,
								n -> settings.auroras = n))));
	}

	private static String nameOf(Atmosphere atmosphere) {
		return Words.of(atmosphere.equals(Atmosphere.NONE) ? "value.minecraft"
				: atmosphere.equals(Atmosphere.SOFT) ? "atmosphere.soft"
						: atmosphere.equals(Atmosphere.FULL) ? "atmosphere.full"
								: "preset.own");
	}

	private static Option<?> strength(String key, Supplier<Integer> get, Consumer<Integer> set) {
		return own(key, 0, MOST_STRENGTH, STRENGTH_STEP, Pages::percentOrOff, get, set);
	}

	/** What moves in the world by itself. */
	private static Pages living(Settings settings) {
		var all = new ArrayList<Option<?>>();
		all.add(new Option.Pick<>(Words.of("option.living"), About.of("living"), List.of(Living.NONE, Living.SOME, Living.ALL),
				Pages::nameOf,
				() -> Costs.chosen(settings), living -> {
					Costs.stop();
					living.apply(settings);
				}));
		if (Costs.arePossible()) {
			all.add(new Option.Action(Words.of("option.effectCosts"), About.of("effectCosts"), Costs::progress,
					() -> Words.of(Costs.areRunning() ? "value.stop" : "value.measure"), Costs::startOrStop));
		}
		return new Pages(Words.of("page.living"), noteOnLiving(settings), Icon.LIVING, withCosts(
				all,
				List.of(
						own("fallingLeaves", 0, 300, 25, Pages::percentOrOff, () -> settings.fallingLeaves,
								n -> settings.fallingLeaves = n),
						own("fireflies", 0, 300, 25, Pages::percentOrOff, () -> settings.fireflies, n -> settings.fireflies = n),
						own("pollen", () -> settings.pollen, on -> settings.pollen = on),
						own("driftingSand", () -> settings.driftingSand, on -> settings.driftingSand = on),
						own("fireSparks", () -> settings.fireSparks, on -> settings.fireSparks = on)),
				List.of(
						own("gustyRain", () -> settings.gustyRain, on -> settings.gustyRain = on),
						own("roofDrops", () -> settings.roofDrops, on -> settings.roofDrops = on),
						own("fineSplashes", () -> settings.fineSplashes, on -> settings.fineSplashes = on),
						own("waterCrowns", () -> settings.waterCrowns, on -> settings.waterCrowns = on),
						own("boatWaves", () -> settings.boatWaves, on -> settings.boatWaves = on),
						own("waterfallMist", () -> settings.waterfallMist, on -> settings.waterfallMist = on)),
				List.of(
						own("blockPieces", 0, 200, 25, Pages::percentOrOff, () -> settings.blockPieces, n -> settings.blockPieces = n),
						own("mobPieces", () -> settings.mobPieces, on -> settings.mobPieces = on)),
				List.of(
						own("swingingDoors", () -> settings.swingingDoors, on -> settings.swingingDoors = on),
						own("swayingLanterns", () -> settings.swayingLanterns, on -> settings.swayingLanterns = on),
						own("flatItems", () -> settings.flatItems, on -> settings.flatItems = on))));
	}

	private static Pages moreLiving(Settings settings) {
		return new Pages(Words.of("page.living"), noteOnLiving(settings), Icon.LIVING, withCosts(
				List.of(
						own("livingAmount", 25, 200, 25, n -> n + " %", () -> settings.livingAmount, n -> settings.livingAmount = n),
						own("livingReach", 16, 64, 8, n -> Words.of("unit.blocks", n), () -> settings.livingReach,
								n -> settings.livingReach = n),
						own("leafRest", 0, 120, 5, n -> n == 0 ? Words.of("value.notAtAll") : Words.of("unit.seconds", n),
								() -> settings.leafRest, n -> settings.leafRest = n)),
				List.of(
						own("moths", () -> settings.moths, on -> settings.moths = on),
						own("caveDust", () -> settings.caveDust, on -> settings.caveDust = on),
						own("lavaBubbles", () -> settings.lavaBubbles, on -> settings.lavaBubbles = on),
						own("oreGlints", () -> settings.oreGlints, on -> settings.oreGlints = on))));
	}

	/**
	 * Next to each effect what it costs, as soon as that is known. While it is measured, nothing else counts than what the player has
	 * chosen.
	 */
	@SafeVarargs
	private static List<List<Option<?>>> withCosts(List<Option<?>>... groups) {
		return Arrays.stream(groups).map(group -> group.stream().<Option<?>>map(Pages::withCosts).toList()).toList();
	}

	private static Option<?> withCosts(Option<?> option) {
		var key = option.about().key();
		if (!Living.names().contains(key)) {
			return option;
		}
		return switch (option) {
			case Option.Toggle toggle -> new Option.Toggle(toggle.name(), toggle.about(), () -> Costs.of(key),
					() -> Costs.areRunning() ? (Boolean) Costs.chosen(Settings.get()).value(key) : toggle.value(), on -> {
						Costs.stop();
						toggle.change(on);
					});
			case Option.Range range ->
				new Option.Range(range.name(), range.about(), () -> Costs.of(key), range.min(), range.max(), range.step(),
						range.appliesOnRelease(), range.label(),
						() -> Costs.areRunning() ? (Integer) Costs.chosen(Settings.get()).value(key) : range.value(), n -> {
							Costs.stop();
							range.change(n);
						});
			default -> option;
		};
	}

	/** Without anything of it there are no changes to the game, and those can only be made when it starts. */
	static String noteOnLiving(Settings settings) {
		return Living.isAnyOn(settings) && !Effects.isPossible() ? Words.of("note.nextStart") : "";
	}

	private static String nameOf(Living living) {
		return Words.of(living.equals(Living.NONE) ? "living.none"
				: living.equals(Living.SOME) ? "living.some" : living.equals(Living.ALL) ? "living.all" : "preset.own");
	}

	private static Pages display(Settings settings, Minecraft game) {
		var options = game.options;
		var window = game.getWindow();
		return new Pages(Words.of("page.display"), Icon.DISPLAY, List.of(
				List.of(
						Option.toggle("fullscreen", options.fullscreen()),
						explained("exclusiveFullscreen", "options.fullscreen.exclusive.mode.tooltip", options.exclusiveFullscreen()),
						resolution(window),
						vsync(options.enableVsync(), settings, game),
						new Option.Range(Option.name(options.framerateLimit()), About.of("framerate"), 1, UNLIMITED_FRAMERATE, 1, false,
								n -> n == UNLIMITED_FRAMERATE ? Words.of("unit.unlimited") : n * FRAMERATE_STEP + " FPS",
								() -> options.framerateLimit().get() / FRAMERATE_STEP,
								n -> options.framerateLimit().set(n * FRAMERATE_STEP)),
						Option.pick("inactivity", options.inactivityFpsLimit(), value -> {}, InactivityFpsLimit.MINIMIZED,
								InactivityFpsLimit.AFK),
						new Option.Range(Option.name(options.gamma()), About.of("brightness"), 0, 100, 1, false, n -> n + " %",
								() -> (int) Math.round(options.gamma().get() * 100), n -> options.gamma().set(n / 100.0)),
						own("nightEyes", 0, 100, 5, Pages::percentOrOff, () -> settings.nightEyes, n -> settings.nightEyes = n)),
				List.of(
						Option.range("guiScale", options.guiScale(), 0, window.calculateScale(0, game.isEnforceUnicode()), 1, true,
								n -> n == 0 ? I18n.get("options.guiScale.auto") : Integer.toString(n)),
						Option.toggle("bobbing", options.bobView())),
				List.of(
						new Option.Pick<>(Words.of("option.frameRate"), About.NOTHING, List.of(0, 1, 2),
								oneOf("value.off", "value.on", "value.slowest"), () -> settings.frameRate, n -> settings.frameRate = n),
						own("coordinates", () -> settings.coordinates, value -> settings.coordinates = value)),
				crosshair(settings), chat(settings)));
	}

	private static List<Option<?>> crosshair(Settings settings) {
		return List.of(
				own("crosshair", 0, Crosshair.Shape.values().length - 1, 1,
						oneOf("value.minecraft", "value.cross", "value.crossAndDot", "value.tee", "value.dot", "value.circle",
								"value.circleAndDot"),
						() -> settings.crosshair, n -> settings.crosshair = n),
				own("crosshairColor", 0, Crosshair.COLORS.length - 1, 1,
						oneOf("value.contrast", "value.white", "value.yellow", "value.orange", "value.red", "value.pink", "value.violet",
								"value.blue",
								"value.cyan", "value.green"),
						() -> settings.crosshairColor, n -> settings.crosshairColor = n),
				own("crosshairSize", 1, 12, 1, n -> Integer.toString(n), () -> settings.crosshairSize, n -> settings.crosshairSize = n),
				own("crosshairGap", 0, 8, 1, n -> n == 0 ? Words.of("value.none") : Integer.toString(n), () -> settings.crosshairGap,
						n -> settings.crosshairGap = n),
				own("crosshairWidth", 50, 200, 25, n -> n + " %", () -> settings.crosshairWidth, n -> settings.crosshairWidth = n));
	}

	private static List<Option<?>> chat(Settings settings) {
		return List.of(
				own("chatSlide", () -> settings.chatSlide, value -> settings.chatSlide = value),
				own("chatHistory", 100, 4000, 100, n -> Words.of("unit.lines", n), () -> settings.chatHistory,
						n -> settings.chatHistory = n),
				own("chatTimes", 0, 2, 1, oneOf("value.off", "value.minutes", "value.seconds"), () -> settings.chatTimes, n -> {
					settings.chatTimes = n;
					ChatLines.renew();
				}));
	}

	private static List<Option<?>> screen(Settings settings, Options options) {
		var all = new ArrayList<Option<?>>(List.of(
				own("instantSneak", () -> settings.instantSneak, value -> settings.instantSneak = value),
				Option.pick("attackIndicator", options.attackIndicator(), value -> {}, AttackIndicatorStatus.OFF,
						AttackIndicatorStatus.CROSSHAIR, AttackIndicatorStatus.HOTBAR),
				Option.toggle("autosave", options.showAutosaveIndicator()),
				own("calmDebug", () -> settings.calmDebug, value -> settings.calmDebug = value)));
		if (Util.getPlatform() == Util.OS.WINDOWS) {
			all.add(explained("dxgi", "options.preferDXGIPresent.tooltip.experimental", options.preferDXGIPresent()));
		} else if (Util.getPlatform() == Util.OS.OSX) {
			all.add(explained("macMenu", "options.macFullscreenMenuVisibility.tooltip", options.macFullscreenMenuVisibility()));
		}
		return all;
	}

	/** Takes effect when the settings are closed, like in Minecraft. The monitor may go dark for a moment. */
	private static Option<?> resolution(Window window) {
		var monitor = window.findBestMonitor();
		int modes = monitor == null ? 0 : monitor.modeCount();
		return new Option.Range(I18n.get("options.fullscreen.exclusive.mode"), About.of("resolution"), -1, modes - 1, 1, false, n -> {
			if (n < 0) {
				return I18n.get("options.fullscreen.current");
			}
			var mode = monitor.mode(n);
			return mode.getWidth() + " × " + mode.getHeight() + ", " + mode.refreshRateLabel() + " Hz";
		}, () -> window.getPreferredFullscreenVideoMode().map(mode -> monitor == null ? -1 : monitor.indexOfMode(mode)).orElse(-1),
				n -> window.setPreferredFullscreenVideoMode(n < 0 ? Optional.empty() : Optional.of(monitor.mode(n))));
	}

	/** Off, on or adaptive. Minecraft only knows the first two, the third is on with a setting of ours. */
	private static Option<?> vsync(OptionInstance<Boolean> option, Settings settings, Minecraft game) {
		return new Option.Pick<>(Option.name(option), About.of("vsync"), List.of(0, 1, 2), oneOf("value.off", "value.on", "value.adaptive"),
				() -> {
					int on = settings.adaptiveSync ? 2 : 1;
					return option.get() ? on : 0;
				}, n -> {
					settings.adaptiveSync = n == 2;
					option.set(n > 0);
					Game.renewVsync(game, n > 0);
				});
	}

	/** Where {@link Corner} shows something, and how. */
	private static List<Option<?>> corner(Settings settings) {
		return List.of(
				own("corner", 0, 3, 1, oneOf("value.topLeft", "value.topRight", "value.bottomLeft", "value.bottomRight"),
						() -> settings.corner, n -> settings.corner = n),
				own("cornerShade", () -> settings.cornerShade, value -> settings.cornerShade = value));
	}

	/** Which messages may pop up. Minecraft has no option for that at all. */
	private static List<Option<?>> notes(Settings settings) {
		return List.of(
				own("advancementNotes", () -> settings.advancementNotes, value -> settings.advancementNotes = value),
				own("recipeNotes", () -> settings.recipeNotes, value -> settings.recipeNotes = value),
				own("systemNotes", () -> settings.systemNotes, value -> settings.systemNotes = value),
				own("tutorialNotes", () -> settings.tutorialNotes, value -> settings.tutorialNotes = value));
	}

	private static Pages engine(Settings settings, Minecraft game) {
		var groups = new ArrayList<List<Option<?>>>();
		groups.add(List.of(
				own("renderer", () -> settings.renderer, value -> {
					settings.renderer = value;
					Horizon.restart();
					Game.rebuild(game);
				}),
				own("hiddenMobs", () -> settings.hiddenMobs, value -> settings.hiddenMobs = value),
				own("threads", 0, Runtime.getRuntime().availableProcessors(), 1, Pages::numberOrAutomatic, () -> settings.threads,
						n -> settings.threads = n),
				own("batching", () -> settings.batching, value -> settings.batching = value),
				own("memory", () -> settings.memory, value -> settings.memory = value)));
		groups.addAll(GraphicsLibrary.groups(game.options));
		var note = whoDraws(Shading.isOn(), Pipelines.areReplaced());
		return new Pages("Damascium", note.isEmpty() ? "" : Words.of(note), Icon.DAMASCIUM, groups);
	}

	/** @return the name of a note if somebody else draws the terrain than the player may think, or nothing */
	static String whoDraws(boolean hasPack, boolean isReplaced) {
		return hasPack ? "note.packTerrain" : isReplaced ? "note.replaced" : "";
	}

	/** @return the name of a note if a pack leaves out what another mod draws, or nothing */
	static String whoIsMissing(boolean hasPack, boolean hasDistantHorizons) {
		return hasPack && hasDistantHorizons ? "note.packHorizon" : "";
	}

	/** An option that only Damascium has. */
	static Option<?> action(String key, String label, Runnable action) {
		return new Option.Action(Words.of("option." + key), About.of(key), Words.of(label), action);
	}

	static Option<?> own(String key, Supplier<Boolean> get, Consumer<Boolean> set) {
		return new Option.Toggle(Words.of("option." + key), About.of(key), get, set);
	}

	static Option<?> own(String key, int min, int max, int step, Function<Integer, String> label, Supplier<Integer> get,
			Consumer<Integer> set) {
		return new Option.Range(Words.of("option." + key), About.of(key), min, max, step, false, label, get, set);
	}

	/** @return the label for values that count from 0 */
	static Function<Integer, String> oneOf(String... keys) {
		return n -> Words.of(keys[n]);
	}

	private static String numberOrAutomatic(int number) {
		return number == 0 ? Words.of("value.automatic") : Integer.toString(number);
	}

	static String percentOrOff(int percent) {
		return percent == 0 ? Words.of("value.off") : percent + " %";
	}

	private static String percent(double share) {
		return Math.round(share * 100) + " %";
	}

	private static List<Option<?>> screens(Settings settings) {
		var screens = new ArrayList<Option<?>>(List.of(
				own("loadingScreen", () -> settings.loadingScreen, value -> settings.loadingScreen = value),
				own("titleScreen", () -> settings.titleScreen, value -> settings.titleScreen = value),
				own("worldScreens", () -> settings.worldScreens, value -> settings.worldScreens = value)));
		if (Preview.isPossible()) {
			screens.add(own("preview", SettingsScreen::isPreview, SettingsScreen::setPreview));
		}
		return screens;
	}
}
