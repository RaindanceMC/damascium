package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Lamps;
import de.raindancer118.damascium.helpers.Wakes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The atmosphere without a shader pack: which parts of it the programs of the terrain have to know in this picture, and the numbers for
 * them. What is off is not in the programs at all, so it costs nothing. See docs/proof/atmosphere.md.
 */
public final class Mood {
	/** The light of the sky and the air change colors. Part of the program whenever one of the next ones is. */
	static final int AIR = 1;
	static final int CLOUDED = 2;
	static final int MIRROR = 4;
	static final int SWAY = 8;
	static final int LAMPS = 16;
	private static final String[] DEFINES = {"AIR", "CLOUDED", "MIRROR", "SWAY", "LAMPS"};

	private static final int KINDS_UNIT = BufferTexture.unit(8);
	private static final int CLOUDS_UNIT = BufferTexture.unit(9);
	private static final int NIGHT_UNIT = BufferTexture.unit(10);
	private static final float[] TORCH = {1.04F, 0.98F, 0.88F};

	/** Below that a shadow would reach too far to the side. */
	private static final float LEAST_HEIGHT_OF_SUN = 0.25F;
	private static final float CLOUD_DARK = 0.3F;
	/** How much of the color of something far away is that of the air, per block. */
	private static final float HAZE = 0.0008F;
	private static final float GLINT = 2.2F;
	/** How fast the sea begins to glow when the player gets there, per picture. */
	private static final float SOONER = 0.01F;

	private static final int WAVES = 3;
	private static final double[] BLOCKS_PER_STEP = {1.9, 4.7, 13};
	private static final double[][] DIRECTIONS = {{0.8, 0.6}, {0.28, 0.96}, {0.96, -0.28}};
	private static final double[] BLOCKS_PER_SECOND = {0.7, 1.1, 1.8};
	private static final float[] STEEPNESS = {0.022F, 0.036F, 0.045F};
	private static final int PERIOD = 256;

	private static final Mood NOW = new Mood();

	private final Settings settings = Settings.get();
	private final Daylight daylight = new Daylight();
	private final Swaying swaying = new Swaying();
	private final Vector3f color = new Vector3f();
	private final Vector3f shade = new Vector3f();
	private final float[] cloudAt = new float[4];
	private final float[] allowed = new float[4];
	private final float[] tilts = new float[Layer.OPAQUE];
	private final float[] glow = new float[4];
	private final float[] skyGlow = new float[3];
	private final float[][] waves = new float[WAVES][4];
	private final Overhead overhead = new Overhead();
	private SpriteKinds kinds;
	private CloudMap clouds;
	private boolean isCloudMapThere;
	private int parts;
	/** Whether there is a sun, and something to add to the sky around it. */
	private boolean isSkyOn;
	private float dark;
	/** How much of an ocean is around the player, 0 to 1. */
	private float ocean;
	private int wakes;
	private float cloudDark;
	private float slopeX;
	private float slopeZ;
	private Vec3 sky = Vec3.ZERO;
	/** The tick in which somebody looked for them. */
	private long lampsOf;

	private Mood() {}

	static Mood now() {
		return NOW;
	}

	/** Which parts are on, one bit each. Changes when settings do, or the world. */
	int parts() {
		return parts;
	}

	/** @return those that mean something for a layer */
	static int of(int layer, int parts) {
		int never = switch (layer) {
			case Layer.SOLID -> MIRROR | SWAY;
			case Layer.TRANSLUCENT -> SWAY;
			default -> MIRROR;
		};
		return parts & ~never;
	}

	static List<String> defines(int parts) {
		var defines = new ArrayList<String>();
		for (int i = 0; i < DEFINES.length; i++) {
			if ((parts >> i & 1) != 0) {
				defines.add(DEFINES[i]);
			}
		}
		return defines;
	}

	boolean isMoving() {
		return (parts & SWAY) != 0;
	}

	Swaying swaying() {
		return swaying;
	}

	/** Without a shader pack, before anything of a picture is drawn. */
	public static void next(ClientLevel level, double ticks, float partialTick, Vec3 camera) {
		NOW.update(level, ticks, partialTick, camera);
	}

	/** A shader pack does all of this in its own way. */
	public static void rest() {
		NOW.parts = 0;
		Wakes.clear();
		NOW.isSkyOn = false;
		Lamps.clear();
	}

	/** After Minecraft has drawn the sky. */
	public static void drawSky(ClientLevel level, Matrix4f view, Matrix4f projection) {
		NOW.addToSky(level, view, projection);
	}

	private void addToSky(ClientLevel level, Matrix4f view, Matrix4f projection) {
		if (isSkyOn && isAirClear()) {
			float share = settings.sunHaze / 100F;
			skyGlow[0] = daylight.glow.x * share;
			skyGlow[1] = daylight.glow.y * share;
			skyGlow[2] = daylight.glow.z * share;
			overhead.draw(level, view, projection, dark, skyGlow, daylight.at, swaying.seconds());
		}
	}

	/** @return whether {@link #tinted} changes anything */
	public static boolean isTinting() {
		return (NOW.parts & AIR) != 0 && NOW.settings.sunlight > 0;
	}

	/**
	 * Everything that is lit takes its color from Minecraft's light map, so the time of day gets in there.
	 *
	 * @param color of the map, with red in the lowest byte
	 * @param block and
	 * @param sky how bright it is, 0 to 15
	 */
	public static int tinted(int color, int block, int sky) {
		return NOW.tint(color, block / 15F, sky / 15F);
	}

	private int tint(int color, float block, float sky) {
		float share = settings.sunlight / 100F;
		float ofSky = sky * (1 - block * (daylight.isNight ? 1 : 0.4F)) * share;
		float ofTorch = block * (1 - sky * (daylight.isNight ? 0 : 1)) * share;
		int tinted = color & 0xFF000000;
		for (int i = 0; i < 3; i++) {
			float factor = (1 + (daylight.tint.get(i) - 1) * ofSky) * (1 + (TORCH[i] - 1) * ofTorch);
			tinted |= Math.clamp(Math.round((color >> 8 * i & 255) * factor), 0, 255) << 8 * i;
		}
		return tinted;
	}

	/** The textures of the blocks are others from now on. */
	public static void forget() {
		if (NOW.kinds != null) {
			NOW.kinds.delete();
			NOW.kinds = null;
		}
		if (NOW.clouds != null) {
			NOW.clouds.delete();
			NOW.clouds = null;
		}
		NOW.isCloudMapThere = false;
	}

	private void update(ClientLevel level, double ticks, float partialTick, Vec3 camera) {
		overhead.begin();
		if (level.getGameTime() != lampsOf) {
			lampsOf = level.getGameTime();
			Lamps.tick(level, camera);
			if (settings.glowingSea > 0 && dark > 0) {
				Wakes.tick(level, camera);
			}
		}
		Lamps.place(camera, partialTick);
		boolean hasSun = level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL && level.dimensionType().hasSkyLight();
		boolean isCloudy = hasSun && settings.cloudShade > 0 && Minecraft.getInstance().options.getCloudsType() != CloudStatus.OFF
				&& !Float.isNaN(level.effects().getCloudHeight()) && cloudMap() != null;
		boolean isMirror = settings.waterMirror > 0 || settings.glowingSea > 0;
		boolean isAir = hasSun && (settings.sunlight > 0 || settings.sunHaze > 0) || isCloudy || isMirror;
		parts = (isAir ? AIR : 0) | (isCloudy ? CLOUDED : 0) | (isMirror ? MIRROR : 0) | (settings.plantSway > 0 ? SWAY : 0)
				| (Lamps.count() > 0 ? LAMPS : 0);
		isSkyOn = hasSun && (settings.sunHaze > 0 || settings.auroras > 0);
		if (parts == 0 && !isSkyOn) {
			return;
		}
		if ((parts & (MIRROR | SWAY)) != 0 && kinds == null) {
			kinds = new SpriteKinds();
		}
		float rain = level.getRainLevel(partialTick);
		if (isAir || isSkyOn) {
			light(level, hasSun, rain, partialTick, camera);
		}
		if (isCloudy) {
			clouds.place(camera, level.effects().getCloudHeight(), ticks, cloudAt);
			float height = Math.max(daylight.at.y, LEAST_HEIGHT_OF_SUN);
			slopeX = daylight.at.x / height;
			slopeZ = daylight.at.z / height;
		}
		swaying.advance(settings.plantSway / 100F, rain, level.getThunderLevel(partialTick), Minecraft.getInstance().isPaused());
	}

	private CloudMap cloudMap() {
		if (!isCloudMapThere) {
			isCloudMapThere = true;
			clouds = CloudMap.read();
		}
		return clouds;
	}

	private void light(ClientLevel level, boolean hasSun, float rain, float partialTick, Vec3 camera) {
		if (hasSun) {
			float angle = level.getSunAngle(partialTick);
			daylight.set(angle, level.getMoonBrightness(), rain);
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
		boolean isClear = isAirClear();
		float haze = hasSun && isClear ? settings.sunHaze / 100F : 0;
		// Without haze the glow is only seen in the water
		float shine = isClear ? Math.max(haze, settings.waterMirror > 0 ? 1 : 0) : 0;
		glow[0] = daylight.glow.x * shine;
		glow[1] = daylight.glow.y * shine;
		glow[2] = daylight.glow.z * shine;
		glow[3] = HAZE * haze * daylight.mist;
		sky = level.getSkyColor(camera, partialTick);
		if (settings.glowingSea > 0 && dark > 0) {
			var biome = level.getBiome(BlockPos.containing(camera));
			float wanted = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) ? 1 : 0;
			ocean += (wanted - ocean) * SOONER;
			wakes = Wakes.place(camera, partialTick);
		}
		double seconds = swaying.seconds();
		for (int size = 0; size < WAVES; size++) {
			double steps = 1 / (BLOCKS_PER_STEP[size] * settings.horizonWaveSize / 100);
			double way = seconds * BLOCKS_PER_SECOND[size] * settings.horizonWaveSpeed / 100;
			waves[size][0] = place((camera.x - way * DIRECTIONS[size][0]) * steps);
			waves[size][1] = place((camera.z - way * DIRECTIONS[size][1]) * steps);
			waves[size][2] = (float) steps;
			waves[size][3] = STEEPNESS[size] * settings.waterWaves / 100F * (1 + rain);
		}
	}

	private static float place(double steps) {
		return (float) (steps - PERIOD * Math.floor(steps / PERIOD));
	}

	/** @return whether the fog is that of the world, not of water, lava, snow or a blind player */
	private static boolean isAirClear() {
		var game = Minecraft.getInstance();
		return game.gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE
				&& !(game.getCameraEntity() instanceof LivingEntity living
						&& (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
	}

	/**
	 * Tells a program of the terrain everything that its parts need.
	 * @param parts those it was made for
	 */
	void tell(Program program, int parts) {
		if ((parts & AIR) != 0) {
			tellAir(program);
		}
		if ((parts & CLOUDED) != 0) {
			clouds.show(CLOUDS_UNIT);
			program.set("CloudMap", CLOUDS_UNIT);
			program.set("CloudAt", cloudAt);
			program.set("CloudSlope", slopeX, slopeZ);
		}
		if ((parts & (MIRROR | SWAY)) != 0) {
			kinds.show(KINDS_UNIT);
			program.set("Kinds", KINDS_UNIT);
		}
		if ((parts & MIRROR) != 0) {
			tellMirror(program);
		}
		if ((parts & SWAY) != 0) {
			swaying.tell(program);
		}
		if ((parts & LAMPS) != 0) {
			program.set("LampCount", Lamps.count());
			program.set("Lamps", Lamps.places(), Lamps.count());
		}
	}

	private void tellAir(Program program) {
		var at = daylight.at;
		program.set("SunAt", at.x, at.y, at.z);
		program.set("SunColor", color.x, color.y, color.z);
		program.set("ShadeColor", shade.x, shade.y, shade.z);
		program.set("CloudDark", cloudDark);
		program.set("Glow", glow);
		program.set("LampsHide", daylight.isNight ? 1F : 1 - daylight.strength);
	}

	private void tellMirror(Program program) {
		float[] tint = RenderSystem.getShaderFogColor();
		program.set("SkyAbove", (float) sky.x, (float) sky.y, (float) sky.z);
		program.set("Mirror", settings.waterMirror / 100F);
		boolean hasNight = overhead.show(NIGHT_UNIT) && isAirClear();
		program.set("Night", NIGHT_UNIT);
		program.set("Dark", hasNight ? dark : 0);
		program.set("SeaGlow", dark * ocean * settings.glowingSea / 100F);
		program.set("StirredCount", wakes);
		if (wakes > 0) {
			program.set("Stirred", Wakes.places(), wakes);
		}
		float glint = settings.waterMirror == 0 ? 0 : GLINT * daylight.strength * (daylight.isNight ? 0.35F : 1);
		program.set("GlintColor", glint * (0.6F + 0.4F * tint[0]), glint * (0.9F - 0.35F * daylight.warmth),
				glint * (0.75F - 0.5F * daylight.warmth));
		program.set("WaterTexel", kinds.waterU, kinds.waterV);
		for (int size = 0; size < WAVES; size++) {
			program.set("NearWave" + size, waves[size]);
		}
	}

	/** What would be on around noon in the usual world while nobody carries a light, to compile the programs for it early. */
	static int expected(Settings settings) {
		boolean isCloudy = settings.cloudShade > 0;
		boolean isMirror = settings.waterMirror > 0 || settings.glowingSea > 0;
		boolean isAir = settings.sunlight > 0 || settings.sunHaze > 0 || isCloudy || isMirror;
		return (isAir ? AIR : 0) | (isCloudy ? CLOUDED : 0) | (isMirror ? MIRROR : 0) | (settings.plantSway > 0 ? SWAY : 0);
	}

	/** Tells the culling how far the wind may move and turn what it tests. The same program may have tested for a shader pack before. */
	void allowMovement(Program culling, boolean isWindy) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			allowed[layer] = isWindy ? reach(layer) : 0;
			tilts[layer] = isWindy ? tilt(layer) : 0;
		}
		culling.set("Loose", allowed);
		culling.set("LoosePerBlock", 0F, 0F);
		culling.set("IsProbed", 0);
		culling.set("Tilt", tilts[Layer.SOLID], tilts[Layer.MIPPED], tilts[Layer.CUTOUT]);
		culling.set("TiltReach", Swaying.FARTHEST);
	}

	/** @return how far something in a layer may go from its place, in blocks */
	float reach(int layer) {
		return isMoving() && kinds != null ? swaying.reach(has(layer, SpriteKinds.PLANT, SpriteKinds.UPPER_HALF),
				has(layer, SpriteKinds.LEAVES)) : 0;
	}

	/** @return how far the faces of a layer may turn, see {@link FaceTilt#of(int)} */
	float tilt(int layer) {
		return isMoving() && kinds != null ? swaying.tilt(has(layer, SpriteKinds.PLANT, SpriteKinds.UPPER_HALF),
				has(layer, SpriteKinds.LEAVES)) : 0;
	}

	private boolean has(int layer, int... any) {
		for (int kind : any) {
			if (kinds.has(layer, kind)) {
				return true;
			}
		}
		return false;
	}
}
