package de.raindancer118.damascium;

import static java.util.stream.Collectors.joining;

import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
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
	/** Up to how many chunks away short and tall grass is drawn. */
	public int grassDistance = Preset.EVERYWHERE;
	/** What the player had before choosing a preset, see there. */
	public String ownMix = "";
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
	/** New lines push the others up softly. */
	public boolean chatSlide = false;
	/** How many lines the chat keeps. Minecraft has 100. */
	public int chatHistory = 100;
	/** What stands in front of each message: 0 nothing, 1 hours and minutes, 2 seconds as well. */
	public int chatTimes = 0;
	/** 0 is that of Minecraft, see Crosshair for the others. The numbers are units of the interface, the width is percent of one. */
	public int crosshair = 0;
	public int crosshairColor = 0;
	public int crosshairSize = 4;
	public int crosshairGap = 0;
	public int crosshairWidth = 100;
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
	/** Lids of chests and shulker boxes move like something with weight. */
	public boolean smoothLids = false;
	// Shapes of blocks, see BlockLooks
	public boolean bushyLeaves = false;
	/** 0 as in Minecraft, 1 with more sheets, 2 in three dimensions. */
	public int cropShape = 0;
	public boolean fullPetals = false;
	public boolean fluffyWool = false;
	/** Writes on redstone how strong it is and which way things go. */
	public boolean redstoneSigns = false;
	/** Percent of the flames in front of the eyes of a player who burns. */
	public int flamesInView = 100;
	/** Whether the key to zoom does anything. */
	public boolean zoom = true;
	// What the interface shows about things: the name of what the player looks at, how long gear and effects last, what was picked up
	public boolean lookedAt = false;
	public boolean gearState = false;
	public boolean effectTimes = false;
	public boolean pickedUp = false;
	/** How strong the rim is that beats like a heart when there is little health left, in percent. */
	public int lowHealth = 0;
	/** Tooltips show what is in a box or on a map, and how much food fills. */
	public boolean tooltipPictures = false;
	// How the head of the player moves, in percent. See CameraMotion
	public int cameraLean = 0;
	public int softLanding = 0;
	public int idleBreath = 0;
	/** How much brighter dark places are, in percent, and how much it was before the key turned it off. */
	public int nightEyes = 0;
	public int nightEyesLast = 60;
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
	/** Shows roughly what the land will be where nobody has been yet, in worlds on this computer. */
	public boolean sketches = true;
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
	/** Added to those that a shader pack makes itself. */
	public int horizonWaves = 0;
	public int horizonWaveSize = 100;
	public int horizonWaveSpeed = 100;
	/** Whether it throws shadows with a shader pack that can do that. */
	public boolean horizonShadows = true;
	/** Whether blocks and far terrain are mixed at the border between them with a shader pack. */
	public boolean mixesBorder = true;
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

	// Without a shader pack, see Atmosphere for what belongs together and what the numbers mean
	/** Light falls from where the sun is, and has its color. */
	public int sunlight = 0;
	/** Clouds throw shadows on the land. */
	public int cloudShade = 0;
	/** Air that glows around a low sun and lies over the land in the morning. */
	public int sunHaze = 0;
	/** Water shows the sky and glitters. */
	public int waterMirror = 0;
	/** Of the waves in that. */
	public int waterWaves = 100;
	/** At night, where waves break and where something moves through it. */
	public int glowingSea = 0;
	/** Plants bend in the wind and leaves tremble. */
	public int plantSway = 0;
	/** What gives light while it is carried around: 0 nothing, 1 what players hold, 2 burning mobs and dropped things as well. */
	public int heldLight = 0;
	/** How much more colorful the picture is. */
	public int vividness = 0;
	/** Bright spots shine into their surroundings. */
	public int bloom = 0;
	/** In some nights: 0 nowhere, 1 where it is cold, 2 everywhere. */
	public int auroras = 0;

	// The living world, see Living for what belongs together. The numbers are percent of the usual amount
	public boolean gustyRain = false;
	public boolean roofDrops = false;
	/** Drops look different on the ground, on leaves and on water. */
	public boolean fineSplashes = false;
	/** When something falls into water. */
	public boolean waterCrowns = false;
	public boolean boatWaves = false;
	public boolean waterfallMist = false;
	public int fallingLeaves = 0;
	public boolean pollen = false;
	public int fireflies = 0;
	public boolean moths = false;
	public boolean fireSparks = false;
	public boolean caveDust = false;
	public boolean lavaBubbles = false;
	public boolean driftingSand = false;
	public boolean oreGlints = false;
	public boolean portalMotes = false;
	public int blockPieces = 0;
	public boolean mobPieces = false;
	public boolean swingingDoors = false;
	public boolean swayingLanterns = false;
	public boolean flatItems = false;
	/** Of all of them together, in percent. */
	public int livingAmount = 100;
	/** Up to how many blocks away. */
	public int livingReach = 32;
	/** How many seconds a leaf stays on the ground. */
	public int leafRest = 15;
	/** What {@link Extras} have turned off and can bring back, like {@code pollen=true,fireflies=100}. */
	public String extrasMix = "";

	/** Below everything the slider has. */
	public static final int CLOUDS_OF_WORLD = -72;
	/** In chunks. */
	public static final int FARTHEST_HORIZON = 1024;
	/** In chunks. No plant is so far away, see docs/proof/horizon.md, 5. */
	public static final int ALL_PLANTS = 72;
	/** Where the render distance ends, whatever it is. */
	public static final int BEHIND_CHUNKS = -1;

	private final Path file;

	public Settings(Path file) {
		this.file = file;
		load();
		keepWithinReason();
	}

	/** As in a new installation. */
	private Settings() {
		file = null;
	}

	/** The file can be edited by hand. */
	void keepWithinReason() {
		shaderResolution = Math.clamp(shaderResolution, 50, 100);
		leafDistance = Math.clamp(leafDistance, 0, Preset.EVERYWHERE);
		grassDistance = Math.clamp(grassDistance, 0, Preset.EVERYWHERE);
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
		horizonWaves = Math.clamp(horizonWaves, 0, 200);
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
		chatHistory = Math.clamp(chatHistory, 100, 4000);
		chatTimes = Math.clamp(chatTimes, 0, 2);
		crosshair = Math.clamp(crosshair, 0, 6);
		crosshairColor = Math.clamp(crosshairColor, 0, 9);
		crosshairSize = Math.clamp(crosshairSize, 1, 12);
		crosshairGap = Math.clamp(crosshairGap, 0, 8);
		crosshairWidth = Math.clamp(crosshairWidth, 50, 200);
		cropShape = Math.clamp(cropShape, 0, 2);
		flamesInView = Math.clamp(flamesInView, 25, 100);
		lowHealth = Math.clamp(lowHealth, 0, 100);
		cameraLean = Math.clamp(cameraLean, 0, 200);
		softLanding = Math.clamp(softLanding, 0, 200);
		idleBreath = Math.clamp(idleBreath, 0, 200);
		nightEyes = Math.clamp(nightEyes, 0, 100);
		sunlight = Math.clamp(sunlight, 0, 200);
		cloudShade = Math.clamp(cloudShade, 0, 200);
		sunHaze = Math.clamp(sunHaze, 0, 300);
		waterMirror = Math.clamp(waterMirror, 0, 200);
		waterWaves = Math.clamp(waterWaves, 0, 300);
		plantSway = Math.clamp(plantSway, 0, 200);
		heldLight = Math.clamp(heldLight, 0, 2);
		vividness = Math.clamp(vividness, 0, 200);
		bloom = Math.clamp(bloom, 0, 200);
		auroras = Math.clamp(auroras, 0, 2);
		glowingSea = Math.clamp(glowingSea, 0, 200);
		nightEyesLast = Math.clamp(nightEyesLast, 5, 100);
	}

	public static Settings get() {
		return Current.SETTINGS;
	}

	private static List<Field> fields() {
		return Arrays.stream(Settings.class.getFields()).filter(field -> !Modifier.isStatic(field.getModifiers())).toList();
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
			put(field, text.strip());
		}
	}

	private void put(Field field, String text) {
		try {
			if (field.getType() == boolean.class) {
				field.setBoolean(this, Boolean.parseBoolean(text));
			} else if (field.getType() == String.class) {
				field.set(this, text);
			} else {
				field.setInt(this, Integer.parseInt(text));
			}
		} catch (NumberFormatException nonsense) {
			LOG.warn("{} is not a value for {}, using the default", text, field.getName());
		} catch (IllegalAccessException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	/** @param name of one of the fields */
	void put(String name, String text) {
		put(field(name), text);
	}

	/** @param name of one of the fields */
	Object value(String name) {
		try {
			return field(name).get(this);
		} catch (IllegalAccessException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static Field field(String name) {
		try {
			return Settings.class.getField(name);
		} catch (NoSuchFieldException unknown) {
			throw new IllegalArgumentException(unknown);
		}
	}

	/** @return everything that is not as in a new installation, an empty text if nothing is */
	public String changes() {
		var usual = new Settings();
		return fields().stream().map(Field::getName).filter(name -> !value(name).equals(usual.value(name)))
				.map(name -> name + "=" + value(name)).collect(joining(", "));
	}

	/** If that is not possible, they are only kept until the game ends. */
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
			WholeFile.write(file, text);
		} catch (IOException failure) {
			LOG.warn("Cannot save the settings in {}", file, failure);
		}
	}
}
