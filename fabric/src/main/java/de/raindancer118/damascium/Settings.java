package de.raindancer118.damascium;

import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Everything that can be set and is not one of Minecraft's own options. Every public field is one line of the file. */
public final class Settings {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	private static final class Current {
		private static final Settings SETTINGS = new Settings(Platform.configFolder().resolve("damascium.properties"));
	}

	/** Off means Minecraft renders the terrain itself. */
	public boolean renderer = true;
	/** Whole parts of the mod, to find out which one gets in the way of another mod. Mixins read these two when the game starts. */
	public boolean batching = true;
	public boolean memory = true;
	public boolean loadingScreen = true;
	public boolean titleScreen = false;
	public boolean worldScreens = false;
	/** Whether the window next to the settings shows a landscape instead of the world, or in the main menu instead of the last place. */
	public boolean previewInWorld = false;
	public boolean previewInMenu = true;

	/** Compiles the programs of shader packs while the game starts and between two worlds instead of when they are needed. */
	public boolean prepareShaders = true;

	// These make the picture worse. See Preset for the values that change nothing
	/** Share of the window's width and height a shader pack draws with, in percent. */
	public int shaderResolution = 100;
	/** Up to how many chunks away leaves keep their holes. */
	public int leafDistance = Preset.EVERYWHERE;
	/** Share of the distance up to which Minecraft draws mobs, items and chests, in percent. */
	public int nearbyThings = 100;
	/** Up to how many chunks away things throw shadows with a shader pack. Never farther than the pack wants. */
	public int shadowDistance = Preset.EVERYWHERE;

	// What can be left out of the picture. Nothing of it changes what happens in the world
	public boolean sky = true;
	public boolean sun = true;
	public boolean moon = true;
	public boolean stars = true;
	public boolean fog = true;
	/** Where the fog at the end of the view begins, in percent of the way that Minecraft chooses. */
	public int fogStart = 100;
	/** Whether the sky, and grass, leaves and water, have the colors of their biome. */
	public boolean skyColors = true;
	public boolean biomeColors = true;
	public boolean vignette = true;
	/** Whether rain and snow can be seen. They fall either way. */
	public boolean rain = true;
	public boolean rainSplashes = true;
	/** Leaves with holes, and rain up to ten blocks away instead of five: 0 as the graphics say, 1 fast, 2 fancy. */
	public int leaves = 0;
	public int rainReach = 0;
	/** Minecraft's own option only goes down to fewer. */
	public boolean anyParticles = true;
	public boolean breakingBlocks = true;
	public boolean brokenBlocks = true;
	/** Names of the kinds of particles that are left out, with commas in between. */
	public String hiddenParticles = "";
	public boolean itemFrames = true;
	public boolean paintings = true;
	public boolean armorStands = true;
	public boolean beaconBeams = true;
	/** How many blocks high the beam of a beacon is at most, or 0 for as high as Minecraft draws it. */
	public int beaconHeight = 0;
	public boolean enchantingBooks = true;
	public boolean movingPistons = true;
	public boolean playerNames = true;
	public boolean itemFrameNames = true;

	/** Whether textures move at all, and which of them. */
	public boolean animations = true;
	public boolean movingWater = true;
	public boolean movingLava = true;
	public boolean movingFire = true;
	public boolean movingPortals = true;
	public boolean movingSculk = true;
	public boolean movingBlocks = true;

	// What stands in the corner of the screen, and which notes appear there
	/** 0 nothing, 1 frames per second, 2 the slowest ones as well. */
	public int frameRate = 0;
	public boolean coordinates = false;
	/** 0 top left, 1 top right, 2 bottom left, 3 bottom right. */
	public int corner = 0;
	public boolean cornerShade = true;
	public boolean advancementNotes = true;
	public boolean recipeNotes = true;
	public boolean systemNotes = true;
	public boolean tutorialNotes = true;
	/** The debug screen counts a few times per second instead of in every picture. */
	public boolean calmDebug = false;
	/** The view drops at once when sneaking. */
	public boolean instantSneak = false;
	/** Chests wrapped as presents: 0 on the days when Minecraft does it, December 24 to 26, 1 always, 2 never. */
	public int christmasChests = 0;
	/** Resource packs may bring models and animations for mobs, like those made for OptiFine. */
	public boolean entityModels = true;
	/** Hair, jackets and trousers of players stand out from their skin. */
	public boolean skinDepth = false;
	/** Capes bend like cloth instead of like a board. */
	public boolean bendingCapes = false;
	/** Dropped things lie on the ground instead of floating above it. */
	public boolean lyingItems = false;
	/** Whether the key to zoom does anything. */
	public boolean zoom = true;
	// What the interface shows about things: the name of what the player looks at, how long gear and effects last, what was picked up
	public boolean lookedAt = false;
	public boolean gearState = false;
	public boolean effectTimes = false;
	public boolean pickedUp = false;
	/** Tooltips show what is in a box or on a map, and how much food fills. */
	public boolean tooltipPictures = false;
	/** Height of the clouds, or {@link #CLOUDS_OF_WORLD} for that of the dimension. */
	public int cloudHeight = CLOUDS_OF_WORLD;
	/** How many chunks away the world can still be seen in a simpler form, or 0 for no farther than it is loaded. */
	public int horizon = 0;
	/** By how many pixels the edges of that may be off. */
	public int horizonError = 3;
	/** A shader pack draws that as well if it knows how to. Otherwise it looks as without one. */
	public boolean shadesHorizon = true;
	/** Makes the land there before anybody has been to it, in worlds on this computer. They become larger that way. */
	public boolean explores = false;
	/** How many chunks away plants still stand there, up to {@link #ALL_PLANTS}. */
	public int horizonPlants = ALL_PLANTS;
	/** Without a shader pack, which never has any there. */
	public boolean horizonTextures = true;
	// How it looks, in percent. See FarLook
	public int horizonHaze = 100;
	/** After how many chunks that begins, or {@link #BEHIND_CHUNKS}. */
	public int horizonHazeStart = BEHIND_CHUNKS;
	public int horizonColor = 100;
	public int horizonBrightness = 100;
	/** From -100, cold, to 100. */
	public int horizonWarmth = 0;
	public int horizonClearness = 100;
	public int horizonReflections = 100;
	/** Or {@link #LIKE_NEARBY}. */
	public int horizonWaves = LIKE_NEARBY;
	public int horizonWaveSize = 100;
	public int horizonWaveSpeed = 100;
	/** Whether it throws shadows with a shader pack that can do that. */
	public boolean horizonShadows = true;
	/** How much of it is made at the same time: 0 little, 1 some, 2 much. */
	public int horizonPace = 1;
	/** For servers: sends players with Damascium what is beyond their render distance. */
	public boolean sendsHorizon = true;

	/** With VSync on, shows a late picture at once. */
	public boolean adaptiveSync = false;
	/** Threads that build chunks, or 0 for as many as fit the processor. */
	public int threads = 0;
	/** How many pictures the processor may be ahead of the graphics card, or 0 for as many as the driver likes. */
	public int framesAhead = 0;
	/** Leaves out mobs that are hidden behind terrain. */
	public boolean hiddenMobs = true;
	/** Which colors the monitor shows, see ColorSpace. Only with a shader pack. */
	public int colorSpace = 0;

	// The living world, see Living for what belongs together. The numbers are percent of the usual amount
	public boolean gustyRain = Living.SOME.gustyRain();
	public boolean roofDrops = Living.SOME.roofDrops();
	/** Drops look different on the ground, on leaves and on water. */
	public boolean fineSplashes = Living.SOME.fineSplashes();
	/** When something falls into water. */
	public boolean waterCrowns = Living.SOME.waterCrowns();
	public boolean boatWaves = Living.SOME.boatWaves();
	public boolean waterfallMist = Living.SOME.waterfallMist();
	public int fallingLeaves = Living.SOME.fallingLeaves();
	public boolean pollen = Living.SOME.pollen();
	public int fireflies = Living.SOME.fireflies();
	public boolean moths = Living.SOME.moths();
	public boolean fireSparks = Living.SOME.fireSparks();
	public boolean caveDust = Living.SOME.caveDust();
	public boolean lavaBubbles = Living.SOME.lavaBubbles();
	public boolean driftingSand = Living.SOME.driftingSand();
	public boolean oreGlints = Living.SOME.oreGlints();
	public int blockPieces = Living.SOME.blockPieces();
	public boolean mobPieces = Living.SOME.mobPieces();
	public boolean swingingDoors = Living.SOME.swingingDoors();
	public boolean swayingLanterns = Living.SOME.swayingLanterns();
	public boolean flatItems = Living.SOME.flatItems();
	/** Of all of them together, in percent. */
	public int livingAmount = 100;
	/** Up to how many blocks away. */
	public int livingReach = 32;
	/** How many seconds a leaf stays on the ground. */
	public int leafRest = 15;

	/** Below everything the slider has. */
	public static final int CLOUDS_OF_WORLD = -72;
	/** In chunks. */
	public static final int FARTHEST_HORIZON = 1024;
	/** In chunks. No plant is so far away, see docs/proof/horizon.md, 5. */
	public static final int ALL_PLANTS = 72;
	/** Where the render distance ends, whatever it is. */
	public static final int BEHIND_CHUNKS = -1;
	/** Water has waves everywhere or nowhere: shader packs make some nearby, Minecraft does not. */
	public static final int LIKE_NEARBY = -1;

	private final Path file;

	public Settings(Path file) {
		this.file = file;
		load();
		// The file can be edited by hand
		shaderResolution = Math.clamp(shaderResolution, 50, 100);
		leafDistance = Math.clamp(leafDistance, 0, Preset.EVERYWHERE);
		horizon = Math.clamp(horizon, 0, FARTHEST_HORIZON);
		horizonError = Math.clamp(horizonError, 1, 8);
		horizonPlants = Math.clamp(horizonPlants, 0, ALL_PLANTS);
		horizonHaze = Math.clamp(horizonHaze, 0, 500);
		horizonHazeStart = Math.clamp(horizonHazeStart, BEHIND_CHUNKS, FARTHEST_HORIZON);
		horizonColor = Math.clamp(horizonColor, 0, 200);
		horizonBrightness = Math.clamp(horizonBrightness, 50, 150);
		horizonWarmth = Math.clamp(horizonWarmth, -100, 100);
		horizonClearness = Math.clamp(horizonClearness, 0, 200);
		horizonReflections = Math.clamp(horizonReflections, 0, 200);
		horizonWaves = Math.clamp(horizonWaves, LIKE_NEARBY, 200);
		horizonWaveSize = Math.clamp(horizonWaveSize, 50, 300);
		horizonWaveSpeed = Math.clamp(horizonWaveSpeed, 0, 300);
		horizonPace = Math.clamp(horizonPace, 0, 2);
		nearbyThings = Math.clamp(nearbyThings, 25, 100);
		shadowDistance = Math.clamp(shadowDistance, 0, Preset.EVERYWHERE);
		fogStart = Math.clamp(fogStart, 0, 100);
		leaves = Math.clamp(leaves, 0, 2);
		rainReach = Math.clamp(rainReach, 0, 2);
		beaconHeight = Math.clamp(beaconHeight, 0, 512);
		frameRate = Math.clamp(frameRate, 0, 2);
		corner = Math.clamp(corner, 0, 3);
		cloudHeight = Math.clamp(cloudHeight, CLOUDS_OF_WORLD, 384);
		threads = Math.clamp(threads, 0, Runtime.getRuntime().availableProcessors());
		christmasChests = Math.clamp(christmasChests, 0, 2);
		framesAhead = Math.clamp(framesAhead, 0, 5);
		colorSpace = Math.clamp(colorSpace, 0, 4);
		fallingLeaves = Math.clamp(fallingLeaves, 0, 300);
		fireflies = Math.clamp(fireflies, 0, 300);
		blockPieces = Math.clamp(blockPieces, 0, 200);
		livingAmount = Math.clamp(livingAmount, 25, 200);
		livingReach = Math.clamp(livingReach, 16, 64);
		leafRest = Math.clamp(leafRest, 0, 120);
	}

	public static Settings get() {
		return Current.SETTINGS;
	}

	private static Iterable<Field> fields() {
		return () -> Arrays.stream(Settings.class.getFields()).filter(field -> !Modifier.isStatic(field.getModifiers()))
				.iterator();
	}

	private void load() {
		if (!Files.exists(file)) {
			return;
		}
		var stored = new Properties();
		try (var reader = Files.newBufferedReader(file)) {
			stored.load(reader);
		} catch (IOException | IllegalArgumentException failure) {
			LOG.warn("Cannot read {}, using the defaults", file, failure);
			return;
		}
		for (var field : fields()) {
			var text = stored.getProperty(field.getName());
			if (text == null) {
				continue;
			}
			try {
				if (field.getType() == boolean.class) {
					field.setBoolean(this, Boolean.parseBoolean(text.strip()));
				} else if (field.getType() == String.class) {
					field.set(this, text.strip());
				} else {
					field.setInt(this, Integer.parseInt(text.strip()));
				}
			} catch (NumberFormatException nonsense) {
				LOG.warn("{} is not a value for {}, using the default", text, field.getName());
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
	}

	public void save() {
		var text = new StringBuilder();
		for (var field : fields()) {
			try {
				text.append(field.getName()).append('=').append(field.get(this)).append('\n');
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}
}
