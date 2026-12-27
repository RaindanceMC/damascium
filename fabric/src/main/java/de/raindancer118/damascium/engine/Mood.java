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
public final class Mood implements SectionsInView.Movement {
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

	private static final Mood NOW = new Mood();

	private final Settings settings = Settings.get();
	private final Air air = new Air();
	private final Swaying swaying = new Swaying();
	private final float[] allowed = new float[4];
	private final float[] tilts = new float[Layer.OPAQUE];
	private final Overhead overhead = new Overhead();
	private SpriteKinds kinds;
	private CloudMap clouds;
	private boolean isCloudMapThere;
	private int parts;
	/** Whether there is a sun, and something to add to the sky around it. */
	private boolean isSkyOn;
	private int wakes;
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
			overhead.draw(level, view, projection, air.dark, air.skyGlow, air.daylight.at, swaying.seconds());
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
		return NOW.air.tint(color, block / 15F, sky / 15F);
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
			if (settings.glowingSea > 0 && air.dark > 0) {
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
			air.clouds(camera, level.effects().getCloudHeight(), ticks, clouds.width, clouds.height);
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
		air.light(hasSun, isAirClear(), level.getSunAngle(partialTick), level.getMoonBrightness(), rain);
		sky = level.getSkyColor(camera, partialTick);
		if (settings.glowingSea > 0 && air.dark > 0) {
			var biome = level.getBiome(BlockPos.containing(camera));
			air.nearSea(biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH));
			wakes = Wakes.place(camera, partialTick);
		}
		air.water(camera, swaying.seconds(), rain);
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
			program.set("CloudAt", air.cloudAt);
			program.set("CloudSlope", air.slopeX, air.slopeZ);
		}
		if ((parts & (MIRROR | SWAY)) != 0) {
			kinds.show(KINDS_UNIT);
			program.set("Kinds", KINDS_UNIT);
		}
		if ((parts & MIRROR) != 0) {
			tellMirror(program);
		}
		if ((parts & SWAY) != 0) {
			program.set("WindPhase", swaying.phases());
			program.set("WindReach", swaying.plants(), swaying.leaves());
		}
		if ((parts & LAMPS) != 0) {
			program.set("LampCount", Lamps.count());
			program.set("Lamps", Lamps.places(), Lamps.count());
		}
	}

	private void tellAir(Program program) {
		var at = air.daylight.at;
		program.set("SunAt", at.x, at.y, at.z);
		program.set("SunColor", air.color.x, air.color.y, air.color.z);
		program.set("ShadeColor", air.shade.x, air.shade.y, air.shade.z);
		program.set("CloudDark", air.cloudDark);
		program.set("Glow", air.glow);
		program.set("LampsHide", air.lampsHide());
	}

	private void tellMirror(Program program) {
		program.set("SkyAbove", (float) sky.x, (float) sky.y, (float) sky.z);
		program.set("Mirror", settings.waterMirror / 100F);
		boolean hasNight = overhead.show(NIGHT_UNIT) && isAirClear();
		program.set("Night", NIGHT_UNIT);
		program.set("Dark", hasNight ? air.dark : 0);
		program.set("SeaGlow", air.seaGlow());
		program.set("StirredCount", wakes);
		if (wakes > 0) {
			program.set("Stirred", Wakes.places(), wakes);
		}
		air.glint(RenderSystem.getShaderFogColor()[0]);
		program.set("GlintColor", air.glint[0], air.glint[1], air.glint[2]);
		program.set("WaterTexel", kinds.waterU, kinds.waterV);
		for (int size = 0; size < Air.WAVES; size++) {
			program.set("NearWave" + size, air.waves[size]);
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

	@Override
	public float reach(int layer) {
		return isMoving() && kinds != null ? swaying.reach(kinds.in(layer)) : 0;
	}

	@Override
	public float tilt(int layer) {
		return isMoving() && kinds != null ? swaying.tilt(kinds.in(layer)) : 0;
	}
}
