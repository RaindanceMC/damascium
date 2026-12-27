package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.textures.FilterMode;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.Lamps;
import de.raindancer118.damascium.helpers.Wakes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The atmosphere without a shader pack: which parts of it the pipelines of the terrain have, and the numbers for them. What is off is not
 * in the shaders at all, so it costs nothing. See docs/proof/atmosphere.md.
 */
public final class Mood implements SectionsInView.Movement {
	/** What the shaders call the numbers. */
	static final String NUMBERS = "Atmosphere";
	/** And what stands where in the atlas. */
	static final String KINDS = "Kinds";

	/** The light of the sky and the air change colors. There whenever one of the next two is. */
	static final int AIR = 1;
	static final int CLOUDED = 2;
	static final int MIRROR = 4;
	static final int SWAY = 8;
	static final int LAMPS = 16;
	/** All that touch the colors of pixels. */
	private static final int PIXELS = AIR | CLOUDED | MIRROR;
	private static final String[] DEFINES = {"AIR", "CLOUDED", "MIRROR", "SWAY", "LAMPS"};
	/** See mood.glsl. */
	private static final int BYTES = 1248;
	/** How fast the light around lamps follows when the player steps outside, per picture. */
	private static final float SOONER = 0.05F;

	private static final Mood NOW = new Mood();
	/** Whether a resource pack has its own shader for the pixels of terrain, so that nothing can be added there. */
	private static boolean isPixelsTaken;

	private final Settings settings = Settings.get();
	private final Air air = new Air();
	private final Swaying swaying = new Swaying();
	private final Overhead overhead = new Overhead();
	private final FrameMemory memory = new FrameMemory("Damascium atmosphere", GpuBuffer.USAGE_UNIFORM);
	private final Matrix4f fromWorld = new Matrix4f();
	private final Quaternionf turn = new Quaternionf();
	private final Vector3f sky = new Vector3f();
	private GpuBufferSlice numbers;
	private ScreenPass tint;
	private TextureResources nothing;
	private SpriteKinds kinds;
	private CloudMap clouds;
	private boolean isCloudMapThere;
	private int parts;
	private boolean hasSun;
	private boolean isSkyOn;
	private int wakes;
	private float day;
	/** The tick in which somebody looked for lamps. */
	private long lampsOf;

	private Mood() {}

	static Mood now() {
		return NOW;
	}

	/** @param isTaken whether the pixels of terrain stay as a resource pack wants them */
	static void look(boolean isTaken) {
		isPixelsTaken = isTaken;
	}

	/** Which parts are on, one bit each. Changes when settings do. */
	int parts() {
		return parts;
	}

	/** @return those that mean something for a layer nearby */
	static int of(int layer, int parts) {
		int never = switch (layer) {
			case Layer.SOLID -> MIRROR | SWAY;
			case Layer.TRANSLUCENT -> SWAY;
			default -> MIRROR;
		};
		return parts & ~never;
	}

	/** @return those that mean something far away */
	static int ofFar(FarDraws.Kind kind, int parts) {
		boolean isClear = kind == FarDraws.Kind.CLEAR || kind == FarDraws.Kind.BORDER;
		return parts & (AIR | CLOUDED | (isClear ? MIRROR : 0));
	}

	/** What will be on. Where there is no sun the numbers say so, because other shaders would have to be compiled first. */
	static int expected() {
		var settings = Settings.get();
		boolean isCloudy = settings.cloudShade > 0 && Minecraft.getInstance().options.cloudStatus().get() != CloudStatus.OFF;
		boolean isMirror = settings.waterMirror > 0 || settings.glowingSea > 0;
		boolean isAir = settings.sunlight > 0 || settings.sunHaze > 0 || isCloudy || isMirror;
		int all = (isAir ? AIR : 0) | (isCloudy ? CLOUDED : 0) | (isMirror ? MIRROR : 0) | (settings.plantSway > 0 ? SWAY : 0)
				| (settings.heldLight > 0 ? LAMPS : 0);
		return isPixelsTaken ? all & ~PIXELS : all;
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

	/** @return what the name of a pipeline with these parts ends with */
	static String suffix(int parts) {
		return parts == 0 ? "" : "_" + String.join("_", defines(parts)).toLowerCase(Locale.ROOT);
	}

	boolean isMoving() {
		return (parts & SWAY) != 0;
	}

	/** Before anything of a picture is drawn. */
	public static void next() {
		var game = Minecraft.getInstance();
		if (game.level == null || PackSource.isOn()) {
			NOW.rest();
		} else {
			NOW.update(game, game.level, Game.camera(game), game.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
	}

	/** Everything was drawn and submitted. Without numbers no shader may ask for them. */
	public static void endFrame() {
		NOW.memory.endFrame();
		NOW.numbers = null;
		NOW.parts = 0;
	}

	private void rest() {
		numbers = null;
		parts = 0;
		isSkyOn = false;
		Wakes.clear();
		Lamps.clear();
	}

	/** Blocks have other textures from now on. */
	static void forget() {
		if (NOW.kinds != null) {
			NOW.kinds.close();
			NOW.kinds = null;
		}
		if (NOW.clouds != null) {
			NOW.clouds.close();
			NOW.clouds = null;
		}
		NOW.isCloudMapThere = false;
	}

	/** @return whether {@link #drawSky} has something to do in this picture */
	public static boolean addsToSky() {
		return NOW.isSkyOn && NOW.numbers != null;
	}

	/** In the pass that has just drawn the sky. */
	public static void drawSky(RenderPass pass) {
		if (addsToSky()) {
			NOW.overhead.show(pass, NOW.numbers, NOW.nothing.textureView());
		}
	}

	/** Everything that is lit takes its color from Minecraft's light map, so the time of day gets in there. In the pass that drew it. */
	public static void tint(RenderPass lightMap) {
		if (NOW.settings.sunlight == 0 || NOW.numbers == null) {
			return;
		}
		if (NOW.tint == null) {
			// Twice the product, because no shader can write more than 1
			NOW.tint = new ScreenPass(ScreenPass.COVER, "tint", new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.SRC_COLOR),
					GpuFormat.RGBA8_UNORM);
		}
		NOW.tint.drawIn(lightMap, NOW.numbers);
	}

	/** @return the numbers for the picture at hand, null if nothing needs any */
	static GpuBufferSlice numbers() {
		return NOW.numbers;
	}

	private void update(Minecraft game, ClientLevel level, Camera camera, float partialTick) {
		var from = camera.position();
		if (level.getGameTime() != lampsOf) {
			lampsOf = level.getGameTime();
			Lamps.tick(level, from);
			if (settings.glowingSea > 0 && air.dark > 0) {
				Wakes.tick(level, from);
			}
		}
		Lamps.place(from, partialTick);
		parts = expected();
		hasSun = level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD && level.dimensionType().hasSkyLight();
		boolean isClear = isAirClear(game, camera);
		boolean isSkyWanted = hasSun && isClear && (settings.sunHaze > 0 || settings.auroras > 0);
		isSkyOn = false;
		if (parts == 0 && !isSkyWanted && settings.bloom == 0 && settings.vividness == 0) {
			return;
		}
		if (nothing == null) {
			// Not while something is drawn, when nothing can be uploaded
			try (var black = new NativeImage(1, 1, true)) {
				nothing = TextureResources.from2dImage(() -> "Damascium nothing", black);
			}
		}
		float rain = level.getRainLevel(partialTick);
		float angle = (float) Math.toRadians(camera.attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partialTick));
		var phase = camera.attributeProbe().getValue(EnvironmentAttributes.MOON_PHASE, partialTick);
		air.light(hasSun, isClear, angle, DimensionType.MOON_BRIGHTNESS_PER_PHASE[phase.index()], rain);
		var eye = BlockPos.containing(from);
		float height = hasSun ? (float) Math.cos(angle) : 0;
		day += (Daylight.smooth(-0.05F, 0.25F, height) * level.getBrightness(LightLayer.SKY, eye) / 15F - day) * SOONER;
		overhead.next(level, eye, isSkyWanted ? air.dark : 0);
		isSkyOn = isSkyWanted && (overhead.aurora() > 0 || settings.sunHaze > 0);
		if (settings.glowingSea > 0 && air.dark > 0) {
			var biome = level.getBiome(eye);
			air.nearSea(biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH));
			wakes = Wakes.place(from, partialTick);
		}
		swaying.advance(settings.plantSway / 100F, rain, level.getThunderLevel(partialTick), game.isPaused());
		air.water(from, swaying.seconds(), rain);
		air.glint(color(camera, EnvironmentAttributes.FOG_COLOR, partialTick).x());
		sky.set(color(camera, EnvironmentAttributes.SKY_COLOR, partialTick));
		if ((parts & CLOUDED) != 0) {
			placeClouds(level, camera, partialTick);
		}
		if ((parts & (MIRROR | SWAY)) != 0 && kinds == null) {
			kinds = new SpriteKinds(BlockModels.current(game.options));
		}
		fromWorld.rotation(camera.rotation().conjugate(turn));
		send(level);
		overhead.paint(numbers);
	}

	private void placeClouds(ClientLevel level, Camera camera, float partialTick) {
		if (!isCloudMapThere) {
			isCloudMapThere = true;
			clouds = CloudMap.read();
		}
		if (clouds == null || !hasSun) {
			air.cloudDark = 0;
			air.cloudAt[3] = Float.NEGATIVE_INFINITY;
			return;
		}
		air.clouds(camera.position(), camera.attributeProbe().getValue(EnvironmentAttributes.CLOUD_HEIGHT, partialTick),
				level.getGameTime() + (double) partialTick, clouds.width, clouds.height);
	}

	private static Vector3fc color(Camera camera, EnvironmentAttribute<Vector3fc> which, float partialTick) {
		return camera.attributeProbe().getValue(which, partialTick);
	}

	/** @return whether the fog is that of the world, not of water, lava, snow or a blind player */
	private static boolean isAirClear(Minecraft game, Camera camera) {
		return camera.getFogType() == FogType.NONE && !(game.getCameraEntity() instanceof LivingEntity living
				&& (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
	}

	/** In the order of mood.glsl. Three numbers and one go together, because until 26.2 putVec3 leaves room for a fourth. */
	private void send(ClientLevel level) {
		var buffer = memory.next(BYTES);
		try (var mapped = Game.map(buffer)) {
			var at = air.daylight.at;
			var to = Std140Builder.intoBuffer(mapped.data());
			to.putMat4f(fromWorld);
			to.putVec4(at.x, at.y, at.z, air.lampsHide());
			to.putVec4(air.color.x, air.color.y, air.color.z, air.cloudDark);
			to.putVec4(air.shade.x, air.shade.y, air.shade.z, settings.waterMirror / 100F);
			put(to, air.glow);
			to.putVec4(air.skyGlow[0], air.skyGlow[1], air.skyGlow[2], overhead.aurora() > 0 ? air.dark : 0);
			put(to, air.cloudAt);
			put(to, swaying.phases());
			to.putVec2(air.slopeX, air.slopeZ).putVec2(swaying.plants(), swaying.leaves());
			to.putVec4(sky.x, sky.y, sky.z, air.seaGlow());
			to.putVec4(air.glint[0], air.glint[1], air.glint[2], Float.intBitsToFloat(Lamps.count()));
			for (var wave : air.waves) {
				put(to, wave);
			}
			to.putVec2(kinds == null ? 0 : kinds.waterU, kinds == null ? 0 : kinds.waterV);
			to.putIVec2(kinds == null ? 0 : kinds.width, kinds == null ? 0 : kinds.height);
			var tint = air.daylight.tint;
			to.putVec4(tint.x, tint.y, tint.z, hasSun ? settings.sunlight / 100F : 0);
			to.putFloat(air.skyByTorch()).putFloat(air.torchUnderSky()).putInt(wakes).putInt(overhead.turn());
			to.putFloat((float) (swaying.seconds() % 3600)).putFloat(NorthernLights.day(level.getDefaultClockTime()) % 997)
					.putFloat(overhead.aurora()).putFloat(day);
			to.putFloat(settings.bloom / 100F).putFloat(settings.vividness / 100F).putVec2(0, 0);
			putAll(to, Lamps.places(), Lamps.MOST);
			putAll(to, Wakes.places(), Wakes.MOST);
		}
		numbers = buffer.slice(0, BYTES);
	}

	private static void put(Std140Builder to, float[] four) {
		to.putVec4(four[0], four[1], four[2], four[3]);
	}

	private static void putAll(Std140Builder to, float[] places, int count) {
		for (int i = 0; i < 4 * count; i += 4) {
			to.putVec4(places[i], places[i + 1], places[i + 2], places[i + 3]);
		}
	}

	/** Gives the terrain in a pass what its parts need, once the pipeline is set. */
	void tell(RenderPass pass, int parts, boolean isNearby) {
		if (parts == 0) {
			return;
		}
		pass.setUniform(NUMBERS, numbers);
		if ((parts & CLOUDED) != 0) {
			pass.setUniform("CloudMap", clouds == null ? nothing.textureView() : clouds.view(),
					RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
		}
		if ((parts & (MIRROR | SWAY)) != 0 && isNearby) {
			pass.setUniform(KINDS, kinds());
		}
		if ((parts & MIRROR) != 0) {
			pass.setUniform("Night", overhead.night(nothing.textureView()),
					RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		}
	}

	/** @return what the terrain nearby reads as {@link #KINDS} */
	GpuBufferSlice kinds() {
		return kinds.buffer.slice();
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
