package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The numbers behind the {@link Mood}, one picture at a time: how the light falls, what is in the air and how the water moves. They follow
 * from the time of day, the weather, the camera and the settings. See docs/proof/atmosphere.md.
 */
final class Air {
	private static final float[] TORCH = {1.04F, 0.98F, 0.88F};

	/** Below that a shadow would reach too far to the side. */
	private static final float LEAST_HEIGHT_OF_SUN = 0.25F;
	private static final float CLOUD_DARK = 0.3F;
	/** How much of the color of something far away is that of the air, per block. */
	private static final float HAZE = 0.0008F;
	private static final float GLINT = 2.2F;
	/** How fast the sea begins to glow when the player gets there, per picture. */
	private static final float SOONER = 0.01F;

	static final int WAVES = 3;
	private static final double[] BLOCKS_PER_STEP = {1.9, 4.7, 13};
	private static final double[][] DIRECTIONS = {{0.8, 0.6}, {0.28, 0.96}, {0.96, -0.28}};
	private static final double[] BLOCKS_PER_SECOND = {0.7, 1.1, 1.8};
	private static final float[] STEEPNESS = {0.022F, 0.036F, 0.045F};
	private static final int PERIOD = 256;

	/** How Minecraft moves its clouds: blocks per tick, blocks per cloud, clouds to the south, and blocks above their height. */
	static final float CLOUD_SPEED = 0.03F;
	static final float CLOUD_WIDTH = 12;
	static final float CLOUD_SOUTH = 0.33F;
	static final float CLOUD_ABOVE = 0.33F;
	/** Half as high as a cloud: the shadow comes from its middle. */
	private static final float CLOUD_MIDDLE = 2;

	private final Settings settings = Settings.get();
	final Daylight daylight = new Daylight();
	/** What the light of the sun adds, and what is left without it. */
	final Vector3f color = new Vector3f();
	final Vector3f shade = new Vector3f(1);
	/** The color of the air in front of the sun, and how much of it there is per block. */
	final float[] glow = new float[4];
	/** What the sky gets around the sun. */
	final float[] skyGlow = new float[3];
	final float[] glint = new float[3];
	/** Where the camera is on the map of the clouds, how much of it a block is, and how far above the camera the clouds are. */
	final float[] cloudAt = new float[4];
	/** For each size where the camera is in them, how many steps a block is, and how steep they are. */
	final float[][] waves = new float[WAVES][4];
	/** How dark the shadow of a cloud is, and how far it goes to the side for each block that the light comes down. */
	float cloudDark;
	float slopeX;
	float slopeZ;
	/** How dark the sky is, 0 to 1. */
	float dark;
	/** How much of an ocean is around the player, 0 to 1. */
	private float ocean;

	/**
	 * @param isClear whether the fog is that of the world, not of water, lava, snow or a blind player
	 * @param angle of the sun, see {@link Daylight#set}
	 */
	void light(boolean hasSun, boolean isClear, float angle, float moon, float rain) {
		if (hasSun) {
			daylight.set(angle, moon, rain);
			dark = Daylight.smooth(-0.06F, 0.16F, -(float) Math.cos(angle)) * (1 - rain);
		} else {
			daylight.at.set(0, 1, 0);
			daylight.color.zero();
			daylight.shade.set(1);
			daylight.glow.zero();
			daylight.strength = 0;
			dark = 0;
		}
		float share = settings.sunlight / 100F;
		daylight.color.mul(share, color);
		Daylight.share(daylight.shade, share, shade);
		cloudDark = CLOUD_DARK * settings.cloudShade / 100F * daylight.strength * (daylight.isNight ? 0.4F : 1);
		float height = Math.max(daylight.at.y, LEAST_HEIGHT_OF_SUN);
		slopeX = daylight.at.x / height;
		slopeZ = daylight.at.z / height;
		float haze = hasSun && isClear ? settings.sunHaze / 100F : 0;
		// Without haze the glow is only seen in the water
		float shine = isClear ? Math.max(haze, settings.waterMirror > 0 ? 1 : 0) : 0;
		for (int i = 0; i < 3; i++) {
			glow[i] = daylight.glow.get(i) * shine;
			skyGlow[i] = daylight.glow.get(i) * haze;
		}
		glow[3] = HAZE * haze * daylight.mist;
	}

	/** By night the light of a torch is brighter than that of the sky. */
	float lampsHide() {
		return daylight.isNight ? 1 : 1 - daylight.strength;
	}

	/** @param isAtSea whether the player is on an ocean or a beach. It takes a while until all of it glows */
	void nearSea(boolean isAtSea) {
		ocean += ((isAtSea ? 1 : 0) - ocean) * SOONER;
	}

	float seaGlow() {
		return dark * ocean * settings.glowingSea / 100F;
	}

	void water(Vec3 camera, double seconds, float rain) {
		for (int size = 0; size < WAVES; size++) {
			double steps = 1 / (BLOCKS_PER_STEP[size] * settings.horizonWaveSize / 100);
			double way = seconds * BLOCKS_PER_SECOND[size] * settings.horizonWaveSpeed / 100;
			waves[size][0] = place((camera.x - way * DIRECTIONS[size][0]) * steps);
			waves[size][1] = place((camera.z - way * DIRECTIONS[size][1]) * steps);
			waves[size][2] = (float) steps;
			waves[size][3] = STEEPNESS[size] * settings.waterWaves / 100F * (1 + rain);
		}
	}

	/** @param redOfFog how much red the fog has */
	void glint(float redOfFog) {
		float bright = settings.waterMirror == 0 ? 0 : GLINT * daylight.strength * (daylight.isNight ? 0.35F : 1);
		glint[0] = bright * (0.6F + 0.4F * redOfFog);
		glint[1] = bright * (0.9F - 0.35F * daylight.warmth);
		glint[2] = bright * (0.75F - 0.5F * daylight.warmth);
	}

	private static float place(double steps) {
		return (float) (steps - PERIOD * Math.floor(steps / PERIOD));
	}

	/**
	 * @param cloudHeight of the lower side, in blocks
	 * @param width of the map of the clouds, in clouds
	 * @param height and how high that is
	 */
	void clouds(Vec3 camera, float cloudHeight, double ticks, int width, int height) {
		cloudAt[0] = share((camera.x + ticks * CLOUD_SPEED) / CLOUD_WIDTH, width);
		cloudAt[1] = share(camera.z / CLOUD_WIDTH + CLOUD_SOUTH, height);
		cloudAt[2] = 1 / (CLOUD_WIDTH * width);
		cloudAt[3] = (float) (cloudHeight + CLOUD_ABOVE + CLOUD_MIDDLE - camera.y);
	}

	private static float share(double cells, int size) {
		return (float) ((cells - (double) Mth.lfloor(cells / size) * size) / size);
	}

	/** How much of its own light a torch keeps under the open sky, and the sky next to a torch. */
	float torchUnderSky() {
		return daylight.isNight ? 0 : 1;
	}

	float skyByTorch() {
		return daylight.isNight ? 1 : 0.4F;
	}

	/**
	 * Everything that is lit takes its color from Minecraft's light map, so the time of day gets in there.
	 *
	 * @param color of the map, with red in the lowest byte
	 * @param block and
	 * @param sky how bright it is, 0 to 1
	 */
	int tint(int color, float block, float sky) {
		float share = settings.sunlight / 100F;
		float ofSky = sky * (1 - block * skyByTorch()) * share;
		float ofTorch = block * (1 - sky * torchUnderSky()) * share;
		int tinted = color & 0xFF000000;
		for (int i = 0; i < 3; i++) {
			float factor = (1 + (daylight.tint.get(i) - 1) * ofSky) * (1 + (TORCH[i] - 1) * ofTorch);
			tinted |= Math.clamp(Math.round((color >> 8 * i & 255) * factor), 0, 255) << 8 * i;
		}
		return tinted;
	}
}
