package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.platform.Window;
import de.raindancer118.damascium.Atmosphere;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Extras;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.engine.ReplacedShaders;
import de.raindancer118.damascium.helpers.ChatLines;
import de.raindancer118.damascium.helpers.Crosshair;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.horizon.Takeover;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.models.PackModels;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Preparation;
import de.raindancer118.damascium.shading.Shading;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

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
	/** In chunks, 0 for off. */
	private static final int[] HORIZONS = {0, 16, 24, 32, 48, 64, 96, 128, 192, 256, 384, 512, 768, Settings.FARTHEST_HORIZON};
	/** Edges are off by one pixel there. */
	private static final int FINEST_HORIZON = 8;
	private static final int PLANTS_STEP_CHUNKS = 8;
	/** In chunks, from very close to very far. */
	private static final int[] HAZE_STARTS = {Settings.BEHIND_CHUNKS, 0, 1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 64, 96, 128, 192, 256, 384,
		512,
		768};
	private static final int BEACON_STEP_BLOCKS = 16;
	/** The end of the slider, for no limit. */
	private static final int MAX_BEACON_BLOCKS = 528;
	private static final int FRAMERATE_STEP = 10;
	/** The end of the slider, which Minecraft takes for no limit. */
	private static final int UNLIMITED_FRAMERATE = 26;
	/** In percent, of what belongs to the atmosphere. */
	private static final int MOST_STRENGTH = 150;
	private static final int STRENGTH_STEP = 10;
	/** In the order of ColorSpace. */
	private static final List<String> COLOR_SPACES = List.of("sRGB", "DCI-P3", "Display P3", "Rec. 2020", "Adobe RGB");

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
		var pages = new ArrayList<Pages>();
		pages.add(distance(game.options));
		if (hasLand()) {
			pages.add(land(settings));
		}
		pages.add(quality(settings, game));
		if (PackFolder.packs != null) {
			pages.add(shaders(settings, PackFolder.packs, openPackSettings));
		}
		pages.add(atmosphere(settings));
		pages.add(living(settings));
		pages.add(display(settings, game));
		pages.add(extras(settings));
		pages.add(new Pages("Damascium", whoDraws(), Icon.DAMASCIUM, List.of(screens(settings))));
		return pages;
	}

	private static List<Pages> advanced(Runnable openPrepared) {
		var game = Minecraft.getInstance();
		var settings = Settings.get();
		var pages = new ArrayList<Pages>();
		if (hasLand() && (Horizon.isPossible() || FarTerrain.isPossible())) {
			pages.add(moreLand(settings));
		}
		pages.add(moreQuality(settings, game));
		pages.add(details(settings, game));
		pages.add(motion(settings));
		if (PackFolder.packs != null) {
			pages.add(moreShaders(settings, PackFolder.packs, openPrepared));
		}
		pages.add(moreLiving(settings));
		pages.add(new Pages(Words.of("page.display"), Icon.DISPLAY,
				List.of(screen(settings, game.options), corner(settings), notes(settings))));
		pages.add(engine(settings, game));
		return pages;
	}

	private static Pages distance(Options options) {
		return new Pages(Words.of("page.distance"), Icon.WORLD, List.of(
				List.of(
						renderDistance(options.renderDistance()),
						Option.range("simulationDistance", options.simulationDistance(), 5, 32, 1, true, n -> Words.of("unit.chunks", n)),
						new Option.Range(Option.name(options.entityDistanceScaling()), About.of("entityDistance"), 2, 20, 1, false,
								n -> percent(n / (double) ENTITY_DISTANCE_PARTS),
								() -> (int) Math.round(options.entityDistanceScaling().get() * ENTITY_DISTANCE_PARTS),
								n -> options.entityDistanceScaling().set(n / (double) ENTITY_DISTANCE_PARTS))),
				List.of(
						Option.pick("clouds", options.cloudStatus(), value -> {}, CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY))));
	}

	/** Whether anything is to be seen beyond the render distance, whoever draws it. */
	private static boolean hasLand() {
		return Horizon.isPossible() || Platform.isLoaded("distanthorizons") && Takeover.isPossible();
	}

	/** The world beyond the render distance, whoever has it. */
	private static Pages land(Settings settings) {
		boolean isOwn = Horizon.isPossible();
		var groups = new ArrayList<List<Option<?>>>();
		groups.add(isOwn ? horizon(settings) : List.of(takeover()));
		if (FarTerrain.isPossible()) {
			groups.add(List.of(
					own("horizonHaze", 0, 500, 10, Pages::percentOrOff, () -> settings.horizonHaze, n -> settings.horizonHaze = n),
					own("horizonHazeStart", 0, HAZE_STARTS.length - 1, 1, Pages::hazeStart,
							() -> stepOf(HAZE_STARTS, settings.horizonHazeStart),
							n -> settings.horizonHazeStart = HAZE_STARTS[n])));
			var light = new ArrayList<Option<?>>();
			if (isOwn) {
				light.add(own("shadesHorizon", () -> settings.shadesHorizon, on -> settings.shadesHorizon = on));
				light.add(own("mixesBorder", () -> settings.mixesBorder, on -> settings.mixesBorder = on));
			}
			light.add(own("horizonShadows", () -> settings.horizonShadows, on -> settings.horizonShadows = on));
			light.add(own("horizonReflections", 0, 200, 5, Pages::percentOrOff, () -> settings.horizonReflections,
					n -> settings.horizonReflections = n));
			groups.add(light);
		}
		return new Pages(Words.of("page.land"), Icon.LAND, groups);
	}

	private static Pages moreLand(Settings settings) {
		var groups = new ArrayList<List<Option<?>>>();
		if (Horizon.isPossible()) {
			groups.add(detailOfLand(settings));
		}
		if (FarTerrain.isPossible()) {
			groups.add(colorOfLand(settings));
			groups.add(farWater(settings));
		}
		return new Pages(Words.of("page.land"), Icon.LAND, groups);
	}

	private static Option<?> takeover() {
		return new Option.Toggle(Words.of("option.takeover"), About.of("takeover"),
				() -> Takeover.count() == 0 ? "" : Words.of("unit.chunks", Takeover.count()), Takeover::isRunning, on -> {
					if (on) {
						Takeover.start();
					} else {
						Takeover.stop();
					}
				});
	}

	private static List<Option<?>> horizon(Settings settings) {
		return List.of(
				own("horizon", 0, HORIZONS.length - 1, 1, n -> n == 0 ? Words.of("value.off") : Words.of("unit.chunks", HORIZONS[n]),
						() -> stepOf(HORIZONS, settings.horizon), n -> {
							settings.horizon = HORIZONS[n];
							Horizon.restart();
						}),
				own("sketches", () -> settings.sketches, on -> {
					settings.sketches = on;
					Horizon.restart();
				}),
				own("explores", () -> settings.explores, on -> {
					settings.explores = on;
					Horizon.restart();
				}));
	}

	private static List<Option<?>> detailOfLand(Settings settings) {
		return List.of(
				own("horizonDetail", 1, FINEST_HORIZON, 1, n -> Integer.toString(n), () -> FINEST_HORIZON + 1 - settings.horizonError,
						n -> settings.horizonError = FINEST_HORIZON + 1 - n),
				own("horizonPlants", 0, Settings.ALL_PLANTS, PLANTS_STEP_CHUNKS,
						n -> n == Settings.ALL_PLANTS ? Words.of("value.everywhere")
								: n == 0 ? Words.of("value.nowhere")
										: Words.of("unit.chunks", n),
						() -> settings.horizonPlants, n -> settings.horizonPlants = n),
				own("horizonTextures", () -> settings.horizonTextures, on -> settings.horizonTextures = on),
				own("horizonPace", 0, 2, 1, oneOf("value.gentle", "value.normal", "value.fast"), () -> settings.horizonPace,
						n -> settings.horizonPace = n));
	}

	private static String hazeStart(int step) {
		int chunks = HAZE_STARTS[step];
		if (chunks == Settings.BEHIND_CHUNKS) {
			return Words.of("value.behindChunks");
		}
		return chunks == 0 ? Words.of("value.atYou") : Words.of("unit.chunks", chunks);
	}

	/** @return the last step that is not farther away, since any number may stand in the file */
	private static int stepOf(int[] steps, int chunks) {
		int step = Arrays.binarySearch(steps, chunks);
		return step < 0 ? -step - 2 : step;
	}

	private static List<Option<?>> colorOfLand(Settings settings) {
		return List.of(
				own("horizonColor", 0, 200, 5, n -> n + " %", () -> settings.horizonColor, n -> settings.horizonColor = n),
				own("horizonBrightness", 50, 150, 5, n -> n + " %", () -> settings.horizonBrightness, n -> settings.horizonBrightness = n),
				own("horizonWarmth", -100, 100, 10, n -> n > 0 ? "+" + n + " %" : n + " %", () -> settings.horizonWarmth,
						n -> settings.horizonWarmth = n));
	}

	private static List<Option<?>> farWater(Settings settings) {
		return List.of(
				own("horizonClearness", 0, 200, 5, n -> n + " %", () -> settings.horizonClearness, n -> settings.horizonClearness = n),
				own("horizonWaves", -5, 200, 5, n -> n < 0 ? Words.of("value.likeNearby") : percentOrOff(n),
						() -> settings.horizonWaves < 0 ? -5 : settings.horizonWaves,
						n -> settings.horizonWaves = n < 0 ? Settings.LIKE_NEARBY : n),
				own("horizonWaveSize", 50, 300, 10, n -> n + " %", () -> settings.horizonWaveSize, n -> settings.horizonWaveSize = n),
				own("horizonWaveSpeed", 0, 300, 10, n -> n + " %", () -> settings.horizonWaveSpeed, n -> settings.horizonWaveSpeed = n));
	}

	/** The slider counts the steps of {@link Distance}, not chunks. */
	private static Option.Range renderDistance(OptionInstance<Integer> option) {
		var about = new About("renderDistance", "", step -> Effect.of("renderDistance", Distance.at((Integer) step)));
		int last = Engine.isUsual() ? Distance.LAST : Distance.placeOf(Distance.MINECRAFTS_MOST);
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
						Option.pick("graphics", options.graphicsMode(), value -> game.levelRenderer.allChanged(), GraphicsStatus.FAST,
								GraphicsStatus.FANCY, GraphicsStatus.FABULOUS),
						likeGraphics("leaves", () -> settings.leaves, n -> {
							settings.leaves = n;
							game.levelRenderer.allChanged();
						}),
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
		return new Pages(Words.of("page.quality"), Icon.QUALITY, List.of(List.of(
				likeGraphics("rainReach", () -> settings.rainReach, n -> settings.rainReach = n),
				new Option.Range(Option.name(options.mipmapLevels()), About.of("mipmaps"), 0, 4, 1, true,
						n -> n == 0 ? Words.of("value.off") : Integer.toString(n), options.mipmapLevels()::get, n -> {
							options.mipmapLevels().set(n);
							game.updateMaxMipLevel(n);
							game.delayTextureReload();
						}),
				own("cloudHeight", Settings.CLOUDS_OF_WORLD, 384, 8,
						n -> n == Settings.CLOUDS_OF_WORLD ? Words.of("value.world") : Words.of("unit.blocks", n),
						() -> settings.cloudHeight, n -> settings.cloudHeight = n),
				Option.pick("chunkUpdates", options.prioritizeChunkUpdates(), value -> {}, PrioritizeChunkUpdates.NONE,
						PrioritizeChunkUpdates.PLAYER_AFFECTED, PrioritizeChunkUpdates.NEARBY))));
	}

	/** Belongs to the graphics in Minecraft, and can be chosen by itself here: 0 follows them, 1 is fast and 2 is fancy. */
	private static Option<?> likeGraphics(String key, Supplier<Integer> get, Consumer<Integer> set) {
		var about = new About(key, "", n -> Effect.of(key, n.equals(0) ? fromGraphics() : n));
		return new Option.Pick<>(Words.of("option." + key), about, List.of(0, 1, 2), n -> switch (n) {
			case 0 -> Words.of("value.graphics");
			case 1 -> I18n.get("options.graphics.fast");
			default -> I18n.get("options.graphics.fancy");
		}, get, set);
	}

	private static int fromGraphics() {
		return Minecraft.useFancyGraphics() ? 2 : 1;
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
						own("vignette", () -> settings.vignette, value -> settings.vignette = value)),
				List.of(
						own("skyColors", () -> settings.skyColors, value -> settings.skyColors = value),
						own("biomeColors", () -> settings.biomeColors, value -> {
							settings.biomeColors = value;
							game.levelRenderer.allChanged();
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
		return BuiltInRegistries.PARTICLE_TYPE.keySet().stream().map(ResourceLocation::toString)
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
		return new Pages(Words.of("page.extras"), Icon.EXTRAS, List.of(List.of(
				own("allExtras", () -> Extras.isAnyOn(settings), Keys::turnExtras)),
				List.of(
						own("christmasChests", 0, 2, 1, oneOf("value.christmas", "value.always", "value.never"),
								() -> settings.christmasChests,
								n -> {
									settings.christmasChests = n;
									StaticBlockEntities.invalidate();
								}),
						own("entityModels", () -> settings.entityModels, value -> {
							settings.entityModels = value;
							PackModels.reload(Minecraft.getInstance());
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
	private static String chunksUpTo(int distance, String none, String all) {
		if (distance == 0) {
			return Words.of(none);
		}
		return distance == Preset.EVERYWHERE ? Words.of(all) : Words.of("unit.chunks", distance);
	}

	private static Pages shaders(Settings settings, ShaderPacks packs, Runnable openPackSettings) {
		var problem = packs.problem() == null ? "" : Words.of("note.problem", packs.problem().replaceAll("\\s+", " "));
		var choices = new ArrayList<Option<?>>();
		choices.add(new Option.Entry(Words.of("option.noShaders"), About.NOTHING, () -> "", "", packs::selected, packs::select));
		for (var name : packs.packs()) {
			var info = !problem.isEmpty() && name.equals(packs.selected()) ? problem : "";
			choices.add(new Option.Entry(PackFolder.label(name), About.textOnly(info), () -> PackFolder.progress(name), name,
					packs::selected, packs::select));
		}
		var actions = new ArrayList<Option<?>>();
		if (!packs.selected().isEmpty()) {
			actions.add(action("packSettings", "value.open", openPackSettings));
		}
		actions.add(action("shaderFolder", "value.open", PackFolder::openFolder));
		actions.add(action("reloadShaders", "value.reload", packs::reload));
		return new Pages(Words.of("page.shaders"), problem, Icon.SHADERS, List.of(choices, actions, List.of(
				own("shaderResolution", 50, 100, 5, n -> n + " %", () -> settings.shaderResolution, n -> settings.shaderResolution = n),
				own("shadowDistance", 0, Preset.EVERYWHERE, 1, n -> chunksUpTo(n, "value.off", "value.pack"),
						() -> settings.shadowDistance, n -> settings.shadowDistance = n))));
	}

	private static Pages moreShaders(Settings settings, ShaderPacks packs, Runnable openPrepared) {
		var others = new ArrayList<Option<?>>();
		others.add(own("prepareShaders", () -> settings.prepareShaders, value -> {
			settings.prepareShaders = value;
			Preparation.start();
		}));
		if (settings.prepareShaders && packs.packs().size() > 1) {
			others.add(action("preparedPacks", "value.choose", openPrepared));
		}
		others.add(own("colorSpace", 0, COLOR_SPACES.size() - 1, 1, COLOR_SPACES::get, () -> settings.colorSpace,
				n -> settings.colorSpace = n));
		return new Pages(Words.of("page.shaders"), Icon.SHADERS, List.of(others));
	}

	/** Which packs are prepared besides the chosen one. */
	static Pages prepared(ShaderPacks packs) {
		var others = packs.packs().stream().filter(name -> !name.equals(packs.selected()))
				.<Option<?>>map(name -> new Option.Toggle(PackFolder.label(name), About.NOTHING, () -> PackFolder.progress(name),
						() -> packs.isPrepared(name), on -> packs.prepare(name, on)))
				.toList();
		return new Pages(Words.of("page.prepared"), Icon.SHADERS, List.of(others));
	}

	/** Light, water, wind and sky without a shader pack. */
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
						resolution(window),
						vsync(options.enableVsync(), settings, window),
						new Option.Range(Option.name(options.framerateLimit()), About.of("framerate"), 1, UNLIMITED_FRAMERATE, 1, false,
								n -> n == UNLIMITED_FRAMERATE ? Words.of("unit.unlimited") : n * FRAMERATE_STEP + " FPS",
								() -> options.framerateLimit().get() / FRAMERATE_STEP,
								n -> options.framerateLimit().set(n * FRAMERATE_STEP)),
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
		return List.of(
				own("instantSneak", () -> settings.instantSneak, value -> settings.instantSneak = value),
				Option.pick("attackIndicator", options.attackIndicator(), value -> {}, AttackIndicatorStatus.OFF,
						AttackIndicatorStatus.CROSSHAIR, AttackIndicatorStatus.HOTBAR),
				Option.toggle("autosave", options.showAutosaveIndicator()),
				own("calmDebug", () -> settings.calmDebug, value -> settings.calmDebug = value));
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

	/** Off, on or adaptive. Minecraft only knows the first two, the third is on with a setting of ours. */
	private static Option<?> vsync(OptionInstance<Boolean> option, Settings settings, Window window) {
		return new Option.Pick<>(Option.name(option), About.of("vsync"), List.of(0, 1, 2), oneOf("value.off", "value.on", "value.adaptive"),
				() -> {
					int on = settings.adaptiveSync ? 2 : 1;
					return option.get() ? on : 0;
				}, n -> {
					settings.adaptiveSync = n == 2;
					option.set(n > 0);
					window.updateVsync(n > 0);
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
		return new Pages("Damascium", whoDraws(), Icon.DAMASCIUM, List.of(List.of(
				own("renderer", () -> settings.renderer, value -> {
					settings.renderer = value;
					game.levelRenderer.allChanged();
				}),
				own("hiddenMobs", () -> settings.hiddenMobs, value -> settings.hiddenMobs = value),
				own("threads", 0, Runtime.getRuntime().availableProcessors(), 1, Pages::numberOrAutomatic, () -> settings.threads,
						n -> settings.threads = n),
				own("framesAhead", 0, 5, 1, Pages::numberOrAutomatic, () -> settings.framesAhead, n -> settings.framesAhead = n),
				own("batching", () -> settings.batching, value -> settings.batching = value),
				own("memory", () -> settings.memory, value -> settings.memory = value))));
	}

	/** @return a note if it is not Damascium, although the player may think so */
	private static String whoDraws() {
		return ReplacedShaders.terrain() ? Words.of("note.replaced") : "";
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

	/** An option that only Damascium has. */
	private static Option<?> own(String key, Supplier<Boolean> get, Consumer<Boolean> set) {
		return new Option.Toggle(Words.of("option." + key), About.of(key), get, set);
	}

	private static Option<?> own(String key, int min, int max, int step, Function<Integer, String> label, Supplier<Integer> get,
			Consumer<Integer> set) {
		return new Option.Range(Words.of("option." + key), About.of(key), min, max, step, false, label, get, set);
	}

	private static Option<?> action(String key, String label, Runnable action) {
		return new Option.Action(Words.of("option." + key), About.of(key), Words.of(label), action);
	}

	/** @return the label for values that count from 0 */
	private static Function<Integer, String> oneOf(String... keys) {
		return n -> Words.of(keys[n]);
	}

	private static String numberOrAutomatic(int number) {
		return number == 0 ? Words.of("value.automatic") : Integer.toString(number);
	}

	private static String percentOrOff(int percent) {
		return percent == 0 ? Words.of("value.off") : percent + " %";
	}

	private static String percent(double share) {
		return Math.round(share * 100) + " %";
	}
}
