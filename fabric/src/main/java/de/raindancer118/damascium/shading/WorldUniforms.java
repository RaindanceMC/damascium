package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.Additions;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.RenderStage;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the shaders of a pack may ask about the world, the player and the picture.
 *
 * <p>Names and meaning come from OptiFine's documentation and from Iris (package uniforms, LGPL-3.0,
 * https://github.com/IrisShaders/Iris).
 */
final class WorldUniforms {
	private static final Minecraft GAME = Minecraft.getInstance();
	private static final int FRAMES = 720720;
	private static final float LONGEST_TIME = 3600;
	/** Beyond this the positions get too large for shaders and start again. */
	private static final double WALK_RANGE = 30000;
	private static final double JUMP_RANGE = 1000;
	/** In the order of the CAT_ macros, the first that fits */
	private static final List<Map.Entry<TagKey<Biome>, Integer>> CATEGORIES = List.of(
			Map.entry(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS, 0), Map.entry(BiomeTags.HAS_VILLAGE_SNOWY, 7),
			Map.entry(BiomeTags.IS_HILL, 2), Map.entry(BiomeTags.IS_TAIGA, 1), Map.entry(BiomeTags.IS_OCEAN, 11),
			Map.entry(BiomeTags.IS_JUNGLE, 3), Map.entry(BiomeTags.IS_FOREST, 10), Map.entry(BiomeTags.IS_BADLANDS, 4),
			Map.entry(BiomeTags.IS_NETHER, 16), Map.entry(BiomeTags.IS_END, 8), Map.entry(BiomeTags.IS_BEACH, 9),
			Map.entry(BiomeTags.HAS_DESERT_PYRAMID, 12), Map.entry(BiomeTags.IS_RIVER, 13), Map.entry(BiomeTags.HAS_CLOSER_WATER_FOG, 14),
			Map.entry(BiomeTags.PLAYS_UNDERWATER_MUSIC, 18), Map.entry(BiomeTags.WITHOUT_ZOMBIE_SIEGES, 15),
			Map.entry(BiomeTags.IS_MOUNTAIN, 17));
	private static final int PLAINS = 5;
	private static final Map<ResourceKey<?>, Integer> BIOMES = biomes();

	final Map<String, UniformValue> values = new HashMap<>();
	/** Those that some program asks for and that are the same for a whole picture */
	private UniformValue[] followed = {};
	private final Directives directives;
	private final PackIds names;
	private final boolean oldHandLight;

	/** Grows with each picture */
	int picture;
	int frame;
	float frameTime;
	float time;
	private long started;
	float partialTick;
	/** Of the camera and without the projection of the hand */
	final Matrix4f view = new Matrix4f();
	final Matrix4f projection = new Matrix4f();
	private final Matrix4f previousView = new Matrix4f();
	private final Matrix4f previousProjection = new Matrix4f();
	final Distance distance = new Distance();
	Matrix4f shadowView = new Matrix4f();
	Matrix4f shadowProjection;
	private double[] place = new double[3];
	private double[] previousPlace = new double[3];
	private Vec3 camera = Vec3.ZERO;
	private Vec3 previousCamera = Vec3.ZERO;
	private final double[] shift = new double[3];
	private Holder<Biome> biome;
	/** Of the effect in the deep dark, known before the picture begins */
	static float darkness;

	// What the draw at hand is about
	RenderStage stage = RenderStage.NONE;
	int entity;
	int blockEntity;
	int item;
	Matrix4f drawView = new Matrix4f();
	Matrix4f drawProjection = new Matrix4f();
	final float[] chunkOffset = new float[3];
	/** Whether the vertices come from {@link Sections} */
	boolean isMarked;
	private final Matrix3f normals = new Matrix3f();

	WorldUniforms(Directives directives, PackIds names, boolean oldHandLight) {
		this.directives = directives;
		this.names = names;
		this.oldHandLight = oldHandLight;
		shadowProjection = LightView.projection(directives);
		camera();
		matrices();
		time();
		player();
		biome();
		dimension();
		smooth();
		drawing();
	}

	/** Macros for the biomes, their numbers are the same as in the uniform "biome". */
	static Map<String, String> biomeMacros() {
		var macros = new LinkedHashMap<String, String>();
		BIOMES.forEach((biome, id) -> macros.put("BIOME_" + biome.location().getPath().toUpperCase(Locale.ROOT), String.valueOf(id)));
		return macros;
	}

	private static Map<ResourceKey<?>, Integer> biomes() {
		var biomes = new LinkedHashMap<ResourceKey<?>, Integer>();
		for (var field : Biomes.class.getFields()) {
			try {
				if (field.get(null) instanceof ResourceKey<?> key) {
					biomes.put(key, biomes.size());
				}
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
		return biomes;
	}

	/** To be called when all programs are there, what none of them asks for does not have to follow the game. */
	void settle() {
		followed = values.values().stream().filter(value -> value.isWanted && !value.perDraw).toArray(UniformValue[]::new);
	}

	/** To be called at the start of each picture, before the first program runs */
	void begin(float partialTick, Matrix4f view, Matrix4f projection) {
		this.partialTick = partialTick;
		picture++;
		frame = (frame + 1) % FRAMES;
		long now = System.nanoTime();
		frameTime = started == 0 ? 0 : (now - started) / 1000000 / 1000F;
		started = now;
		time += frameTime;
		if (time >= LONGEST_TIME) {
			time = 0;
		}
		previousView.set(this.view);
		previousProjection.set(this.projection);
		this.view.set(view);
		this.projection.set(projection);
		distance.begin(partialTick, projection);
		moveCamera();
		shadowView = LightView.view(directives, sunAngle(), camera.x, camera.y, camera.z);
		biome = level() == null || GAME.getCameraEntity() == null ? null : level().getBiome(GAME.getCameraEntity().blockPosition());
		for (var value : followed) {
			value.refresh(picture);
		}
	}

	private void moveCamera() {
		previousCamera = camera;
		camera = GAME.gameRenderer.getMainCamera().getPosition();
		var next = new double[] {camera.x + shift[0], camera.y, camera.z + shift[2]};
		previousPlace = place;
		place = next;
		for (int i = 0; i < 3; i += 2) {
			if (Math.abs(place[i]) > WALK_RANGE || Math.abs(place[i] - previousPlace[i]) > JUMP_RANGE) {
				double back = place[i] - place[i] % WALK_RANGE;
				shift[i] -= back;
				place[i] -= back;
				previousPlace[i] -= back;
			}
		}
	}

	private static ClientLevel level() {
		return GAME.level;
	}

	float skyAngle() {
		return GAME.level.getTimeOfDay(partialTick);
	}

	float sunAngle() {
		float angle = skyAngle();
		return angle < 0.75F ? angle + 0.25F : angle - 0.75F;
	}

	/** Where the sun or the moon stands, whichever throws the shadows, from the camera and in the axes of the world */
	Vector3f towardsLight() {
		return LightView.place(new Matrix4f(), directives.sunPathRotation, skyAngle(), sunAngle() <= 0.5F ? 1 : -1);
	}

	// Ways to add a value

	private void floats(String name, int size, UniformValue.Floats fill) {
		values.put(name, UniformValue.floats(size, false, fill));
	}

	private void number(String name, Supplier<? extends Number> value) {
		values.put(name, UniformValue.floats(1, false, to -> to[0] = value.get().floatValue()));
	}

	private void whole(String name, IntSupplier value) {
		values.put(name, UniformValue.ints(1, false, to -> to[0] = value.getAsInt()));
	}

	private void flag(String name, BooleanSupplier value) {
		whole(name, () -> value.getAsBoolean() ? 1 : 0);
	}

	private void matrix(String name, boolean perDraw, Supplier<Matrix4f> value) {
		values.put(name, UniformValue.floats(16, perDraw, to -> value.get().get(to)));
	}

	private void place(String name, Supplier<Vec3> value) {
		floats(name, 3, to -> {
			var place = value.get();
			to[0] = (float) place.x;
			to[1] = (float) place.y;
			to[2] = (float) place.z;
		});
	}

	private void perDraw(String name, int size, UniformValue.Floats fill) {
		values.put(name, UniformValue.floats(size, true, fill));
	}

	private void wholePerDraw(String name, IntSupplier value) {
		values.put(name, UniformValue.ints(1, true, to -> to[0] = value.getAsInt()));
	}

	// The values

	private void camera() {
		number("near", () -> 0.05F);
		number("far", () -> GAME.options.getEffectiveRenderDistance() * 16);
		floats("cameraPosition", 3, to -> copy(place, to));
		floats("previousCameraPosition", 3, to -> copy(previousPlace, to));
		number("eyeAltitude", () -> place[1]);
		values.put("cameraPositionInt", UniformValue.ints(3, false, to -> floor(camera, to)));
		values.put("previousCameraPositionInt", UniformValue.ints(3, false, to -> floor(previousCamera, to)));
		place("cameraPositionFract", () -> fraction(camera));
		place("previousCameraPositionFract", () -> fraction(previousCamera));
		number("viewWidth", () -> GAME.getMainRenderTarget().width);
		number("viewHeight", () -> GAME.getMainRenderTarget().height);
		number("aspectRatio", () -> (float) GAME.getMainRenderTarget().width / GAME.getMainRenderTarget().height);
		flag("firstPersonCamera", () -> GAME.options.getCameraType().isFirstPerson());
		place("eyePosition", WorldUniforms::eyes);
		place("relativeEyePosition", () -> camera.subtract(eyes()));
		place("playerLookVector",
				() -> GAME.getCameraEntity() instanceof LivingEntity living ? living.getViewVector(partialTick) : Vec3.ZERO);
		place("playerBodyVector", () -> GAME.getCameraEntity().getForward());
		number("dhNearPlane", () -> distance.near);
		number("dhFarPlane", () -> distance.far);
		whole("dhRenderDistance", () -> distance.reach);
	}

	private static void copy(double[] from, float[] to) {
		for (int i = 0; i < 3; i++) {
			to[i] = (float) from[i];
		}
	}

	private static void floor(Vec3 place, int[] to) {
		to[0] = (int) Math.floor(place.x);
		to[1] = (int) Math.floor(place.y);
		to[2] = (int) Math.floor(place.z);
	}

	private static Vec3 fraction(Vec3 place) {
		return new Vec3(place.x - Math.floor(place.x), place.y - Math.floor(place.y), place.z - Math.floor(place.z));
	}

	private static Vec3 eyes() {
		return GAME.getCameraEntity().getEyePosition(GAME.getTimer().getGameTimeDeltaPartialTick(true));
	}

	private void matrices() {
		matrix("gbufferModelView", false, () -> view);
		matrix("gbufferModelViewInverse", false, () -> view.invert(new Matrix4f()));
		matrix("gbufferPreviousModelView", false, () -> previousView);
		matrix("gbufferProjection", false, () -> projection);
		matrix("gbufferProjectionInverse", false, () -> projection.invert(new Matrix4f()));
		matrix("gbufferPreviousProjection", false, () -> previousProjection);
		matrix("dhProjection", false, () -> distance.projection);
		matrix("dhPreviousProjection", false, () -> distance.previousProjection);
		matrix("dhProjectionInverse", false, () -> distance.projection.invert(new Matrix4f()));
		matrix("shadowModelView", false, () -> shadowView);
		matrix("shadowModelViewInverse", false, () -> shadowView.invert(new Matrix4f()));
		matrix("shadowProjection", false, () -> shadowProjection);
		matrix("shadowProjectionInverse", false, () -> shadowProjection.invert(new Matrix4f()));
		direction("sunPosition", () -> LightView.place(view, directives.sunPathRotation, skyAngle(), 100));
		direction("moonPosition", () -> LightView.place(view, directives.sunPathRotation, skyAngle(), -100));
		direction("shadowLightPosition",
				() -> LightView.place(view, directives.sunPathRotation, skyAngle(), sunAngle() <= 0.5F ? 100 : -100));
		direction("upPosition", () -> view.transformDirection(new Vector3f(0, 100, 0)));
	}

	private void direction(String name, Supplier<Vector3f> value) {
		values.put(name, UniformValue.floats(3, false, to -> {
			var direction = value.get();
			to[0] = direction.x;
			to[1] = direction.y;
			to[2] = direction.z;
		}));
	}

	private static int dayTime(boolean fixed) {
		long now = level().getDayTime() % 24000;
		return (int) (fixed ? level().dimensionType().fixedTime().orElse(now) : now);
	}

	private void time() {
		whole("frameCounter", () -> frame);
		number("frameTime", () -> frameTime);
		number("frameTimeCounter", () -> time);
		whole("worldTime", () -> dayTime(level().dimension() != Level.END && level().dimension() != Level.NETHER));
		whole("worldDay", () -> (int) (level().getDayTime() / 24000));
		whole("moonPhase", () -> level().getMoonPhase());
		number("sunAngle", this::sunAngle);
		number("shadowAngle", () -> LightView.shadowAngle(sunAngle()));
		number("cloudTime", () -> (GAME.levelRenderer.ticks + partialTick) * 0.03F);
		values.put("currentDate", UniformValue.ints(3, false, to -> {
			var now = LocalDateTime.now();
			to[0] = now.getYear();
			to[1] = now.getMonthValue();
			to[2] = now.getDayOfMonth();
		}));
		values.put("currentTime", UniformValue.ints(3, false, to -> {
			var now = LocalDateTime.now();
			to[0] = now.getHour();
			to[1] = now.getMinute();
			to[2] = now.getSecond();
		}));
		values.put("currentYearTime", UniformValue.ints(2, false, to -> {
			var now = LocalDateTime.now();
			to[0] = (now.getDayOfYear() - 1) * 86400 + now.toLocalTime().toSecondOfDay();
			to[1] = now.toLocalDate().lengthOfYear() * 86400 - to[0];
		}));
	}

	private static boolean player(Predicate<LocalPlayer> question) {
		return GAME.player != null && question.test(GAME.player);
	}

	/** Bars like health only count for players who can lose something, for others they are -1. */
	private void bar(String name, ToDoubleFunction<LocalPlayer> value) {
		number(name, () -> GAME.player == null || !GAME.gameMode.getPlayerMode().isSurvival() ? -1 : value.applyAsDouble(GAME.player));
	}

	private void player() {
		flag("hideGUI", () -> GAME.options.hideGui);
		flag("isRightHanded", () -> GAME.options.mainHand().get() == HumanoidArm.RIGHT);
		flag("isSpectator", () -> GAME.gameMode.getPlayerMode() == GameType.SPECTATOR);
		flag("is_sneaking", () -> player(Entity::isCrouching));
		flag("is_sprinting", () -> player(Entity::isSprinting));
		flag("is_hurt", () -> player(player -> player.hurtTime > 0));
		flag("is_invisible", () -> player(Entity::isInvisible));
		flag("is_burning", () -> player(Entity::isOnFire));
		flag("is_on_ground", () -> player(Entity::onGround));
		whole("isEyeInWater", WorldUniforms::fluid);
		number("blindness", WorldUniforms::blindness);
		number("darknessFactor",
				() -> GAME.getCameraEntity() instanceof LivingEntity living && living.getEffect(MobEffects.DARKNESS) != null
						? living.getEffect(MobEffects.DARKNESS).getBlendFactor(living, partialTick)
						: 0);
		number("darknessLightFactor", () -> darkness);
		number("nightVision", this::nightVision);
		number("playerMood", () -> GAME.getCameraEntity() instanceof LocalPlayer player ? Math.clamp(player.getCurrentMood(), 0, 1) : 0);
		number("screenBrightness", () -> GAME.options.gamma().get());
		bar("currentPlayerHealth", player -> player.getHealth() / player.getMaxHealth());
		bar("maxPlayerHealth", LivingEntity::getMaxHealth);
		bar("currentPlayerHunger", player -> player.getFoodData().getFoodLevel() / 20F);
		number("maxPlayerHunger", () -> 20);
		bar("currentPlayerArmor", player -> player.getArmorValue() / 50F);
		number("maxPlayerArmor", () -> 50);
		bar("currentPlayerAir", player -> (float) player.getAirSupply() / player.getMaxAirSupply());
		bar("maxPlayerAir", Entity::getMaxAirSupply);
		values.put("eyeBrightness", UniformValue.ints(2, false, WorldUniforms::eyeBrightness));
		held("", InteractionHand.MAIN_HAND);
		held("2", InteractionHand.OFF_HAND);
		whole("currentSelectedBlockId", () -> selected() == null ? 0 : names.block(level().getBlockState(selected())));
		place("currentSelectedBlockPos", () -> selected() == null ? new Vec3(-256, -256, -256) : selected().getCenter().subtract(camera));
	}

	private static BlockPos selected() {
		return GAME.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && !GAME.options.hideGui
				&& !level().getBlockState(hit.getBlockPos()).isAir() && level().getWorldBorder().isWithinBounds(hit.getBlockPos())
						? hit.getBlockPos()
						: null;
	}

	private void held(String end, InteractionHand hand) {
		whole("heldItemId" + end, () -> GAME.player == null ? -1 : names.item(GAME.player.getItemInHand(hand).getItem()));
		whole("heldBlockLightValue" + end, () -> {
			int own = glow(hand);
			// With one torch in the other hand the first hand shines as well in old packs
			return oldHandLight && hand == InteractionHand.MAIN_HAND ? Math.max(own, glow(InteractionHand.OFF_HAND)) : own;
		});
		floats("heldBlockLightColor" + end, 3, to -> to[0] = to[1] = to[2] = 1);
	}

	private static int glow(InteractionHand hand) {
		return GAME.player != null && GAME.player.getItemInHand(hand).getItem() instanceof BlockItem item
				? item.getBlock().defaultBlockState().getLightEmission()
				: 0;
	}

	private static int fluid() {
		return switch (GAME.gameRenderer.getMainCamera().getFluidInCamera()) {
			case WATER -> 1;
			case LAVA -> 2;
			case POWDER_SNOW -> 3;
			case NONE -> 0;
		};
	}

	private static float blindness() {
		var effect = GAME.getCameraEntity() instanceof LivingEntity living ? living.getEffect(MobEffects.BLINDNESS) : null;
		return effect == null ? 0 : effect.isInfiniteDuration() ? 1 : Math.clamp(effect.getDuration() / 20F, 0, 1);
	}

	private float nightVision() {
		if (GAME.getCameraEntity() instanceof LivingEntity living && living.hasEffect(MobEffects.NIGHT_VISION)) {
			float strength = GameRenderer.getNightVisionScale(living, partialTick);
			if (strength > 0) {
				return Math.min(strength, 1);
			}
		}
		return player(player -> player.hasEffect(MobEffects.CONDUIT_POWER)) ? Math.clamp(GAME.player.getWaterVision(), 0, 1) : 0;
	}

	private static void eyeBrightness(int[] to) {
		var eyes = GAME.getCameraEntity();
		if (eyes == null || level() == null) {
			return;
		}
		var pos = BlockPos.containing(eyes.getX(), eyes.getEyeY(), eyes.getZ());
		to[0] = level().getBrightness(LightLayer.BLOCK, pos) * 16;
		to[1] = level().getBrightness(LightLayer.SKY, pos) * 16;
	}

	private void biome() {
		whole("biome", () -> at(biome -> BIOMES.getOrDefault(biome.unwrapKey().orElse(null), 0)));
		whole("biome_category", () -> at(biome -> CATEGORIES.stream().filter(entry -> biome.is(entry.getKey())).findFirst()
				.map(Map.Entry::getValue).orElse(PLAINS)));
		whole("biome_precipitation", () -> at(WorldUniforms::precipitation));
		number("rainfall", () -> biome == null ? 0 : Additions.climate(biome.value()).downfall());
		number("temperature", () -> biome == null ? 0 : biome.value().getBaseTemperature());
	}

	private int at(ToIntFunction<Holder<Biome>> question) {
		return biome == null ? 0 : question.applyAsInt(biome);
	}

	private static int precipitation(Holder<Biome> biome) {
		return switch (biome.value().getPrecipitationAt(GAME.getCameraEntity().blockPosition())) {
			case NONE -> 0;
			case RAIN -> 1;
			case SNOW -> 2;
		};
	}

	private void dimension() {
		whole("bedrockLevel", () -> level().dimensionType().minY());
		number("cloudHeight", () -> level().effects().getCloudHeight());
		whole("heightLimit", () -> level().dimensionType().height());
		whole("logicalHeightLimit", () -> level().dimensionType().logicalHeight());
		flag("hasCeiling", () -> level().dimensionType().hasCeiling());
		flag("hasSkylight", () -> level().dimensionType().hasSkyLight());
		number("ambientLight", () -> level().dimensionType().ambientLight());
		number("rainStrength", this::rain);
		number("thunderStrength", () -> Math.clamp(level().getThunderLevel(partialTick), 0, 1));
		place("skyColor", () -> level().getSkyColor(GAME.getCameraEntity().position(), partialTick));
		floats("lightningBoltPosition", 4, to -> {
			Arrays.fill(to, 0);
			for (var entity : level().entitiesForRendering()) {
				if (entity instanceof LightningBolt) {
					var way = entity.getPosition(partialTick).subtract(camera);
					to[0] = (float) way.x;
					to[1] = (float) way.y;
					to[2] = (float) way.z;
					to[3] = 1;
					return;
				}
			}
		});
		whole("currentColorSpace", () -> Settings.get().colorSpace);
	}

	private float rain() {
		return Math.clamp(level().getRainLevel(partialTick), 0, 1);
	}

	/** Values that follow others slowly. They have to be asked in every picture. */
	private void smooth() {
		var wetness = new SmoothedValue();
		number("wetness", () -> wetness.follow(rain(), directives.wetnessHalfLife, directives.drynessHalfLife, frameTime));
		var block = new SmoothedValue();
		var sky = new SmoothedValue();
		values.put("eyeBrightnessSmooth", UniformValue.ints(2, false, to -> {
			eyeBrightness(to);
			to[0] = (int) block.follow(to[0], directives.eyeBrightnessHalfLife, directives.eyeBrightnessHalfLife, frameTime);
			to[1] = (int) sky.follow(to[1], directives.eyeBrightnessHalfLife, directives.eyeBrightnessHalfLife, frameTime);
		}));
		// Uniforms of well known packs that Iris had before packs could define their own
		smooth("rainStrengthS", 15, 15, this::rain);
		smooth("rainFactor", 15, 15, this::rain);
		smooth("rainStrengthShiningStars", 10, 11, this::rain);
		smooth("rainStrengthS2", 70, 1, this::rain);
		smooth("isDry", 20, 10, () -> at(WorldUniforms::precipitation) == 0 ? 1F : 0);
		smooth("isRainy", 20, 10, () -> at(WorldUniforms::precipitation) == 1 ? 1F : 0);
		smooth("isSnowy", 20, 10, () -> at(WorldUniforms::precipitation) == 2 ? 1F : 0);
		smooth("frameTimeSmooth", 5, 5, () -> frameTime);
		smooth("eyeBrightnessM", 5, 5, WorldUniforms::skyAtEyes);
		smooth("inSwamp", 5, 5, () -> biome != null && biome.is(BiomeTags.HAS_CLOSER_WATER_FOG) ? 1F : 0);
		smooth("isPrecipitationRain", 6, 6, () -> at(WorldUniforms::precipitation) == 1 && place[1] < 96 ? 1F : 0);
		smooth("touchmybody", 0, 0.1F, () -> player(player -> player.hurtTime > 0 || player.deathTime > 0) ? 0.4F : 0);
		smooth("sneakSmooth", 2, 0.9F, () -> player(Entity::isCrouching) ? 1F : 0);
		smooth("burningSmooth", 1, 2, () -> player(Entity::isOnFire) ? 1F : 0);
		var cave = new SmoothedValue();
		number("isEyeInCave", () -> {
			float depth = cave.follow(GAME.getCameraEntity().getEyeY() < 5 ? 1 - skyAtEyes() : 0, 6, 12, frameTime);
			return fluid() == 0 ? depth : 0;
		});
		var moved = new SmoothedValue();
		smooth("starter", 20, 20, () -> {
			double way = Math.abs(place[0] - previousPlace[0]) + Math.abs(place[1] - previousPlace[1])
					+ Math.abs(place[2] - previousPlace[2]);
			return moved.follow(way > 0 && way < 1 ? 1 : 0, 0, 31536000, frameTime);
		});
		number("velocity", this::velocity);
		var speed = new SmoothedValue();
		number("effectStrength",
				() -> 1 - Math.exp(-speed.follow(frameTime == 0 ? 0 : velocity() / frameTime, 1, 1.5F, frameTime) * 0.003906F));
		number("BiomeTemp", () -> biome == null ? 0 : biome.value().getBaseTemperature());
		number("timeAngle", () -> dayTime(true) / 24000F);
		number("timeBrightness", () -> Math.max(Math.sin(dayTime(true) / 24000F * Math.PI * 2), 0));
		number("moonBrightness", () -> Math.max(Math.sin(dayTime(true) / 24000F * Math.PI * -2), 0));
		number("shadowFade", () -> fade(0.23, 100));
		number("shdFade", () -> fade(0.225, 40));
		number("blindFactor", () -> {
			float root = Math.clamp(blindness() * 2 - 1, 0F, 1F);
			return root * root;
		});
		number("day", WorldUniforms::day);
		number("night", WorldUniforms::night);
		number("dawnDusk", () -> 1 - day() - night());
	}

	private void smooth(String name, float up, float down, Supplier<Float> value) {
		var smooth = new SmoothedValue();
		number(name, () -> smooth.follow(value.get(), up, down, frameTime));
	}

	private static float skyAtEyes() {
		var both = new int[2];
		eyeBrightness(both);
		return both[1] / 240F;
	}

	private float velocity() {
		double x = place[0] - previousPlace[0];
		double y = place[1] - previousPlace[1];
		double z = place[2] - previousPlace[2];
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	private double fade(double from, double speed) {
		return Math.clamp(1 - (Math.abs(Math.abs(sunAngle() - 0.5) - 0.25) - from) * speed, 0, 1);
	}

	private static float hoursToNoon() {
		return Math.abs((dayTime(true) / 1000F + 6) % 24 - 12);
	}

	private static float day() {
		return Math.clamp(5.4F - hoursToNoon(), 0, 1);
	}

	private static float night() {
		return Math.clamp(hoursToNoon() - 6, 0, 1);
	}

	/** Values that may change from draw to draw */
	private void drawing() {
		wholePerDraw("renderStage", () -> stage.ordinal());
		wholePerDraw("entityId", () -> entity);
		wholePerDraw("blockEntityId", () -> blockEntity);
		wholePerDraw("currentRenderedItemId", () -> item);
		matrix("iris_ModelViewMat", true, () -> drawView);
		matrix("iris_ProjMat", true, () -> drawProjection);
		matrix("iris_TextureMat", true, RenderSystem::getTextureMatrix);
		perDraw("iris_NormalMat", 9, to -> {
			drawView.normal(normals).get(to);
		});
		perDraw("iris_ColorModulator", 4, to -> System.arraycopy(RenderSystem.getShaderColor(), 0, to, 0, 4));
		perDraw("iris_ChunkOffset", 3, to -> System.arraycopy(chunkOffset, 0, to, 0, 3));
		wholePerDraw("iris_Marked", () -> isMarked ? 1 : 0);
		perDraw("iris_LineWidth", 1, to -> to[0] = RenderSystem.getShaderLineWidth());
		perDraw("iris_ScreenSize", 2, to -> {
			to[0] = GAME.getMainRenderTarget().width;
			to[1] = GAME.getMainRenderTarget().height;
		});
		for (String prefix : List.of("iris_Fog", "fog")) {
			perDraw(prefix + "Start", 1, to -> to[0] = RenderSystem.getShaderFogStart());
			perDraw(prefix + "End", 1, to -> to[0] = RenderSystem.getShaderFogEnd());
			perDraw(prefix + "Density", 1, to -> to[0] = Math.max(0, fogDensity()));
		}
		perDraw("iris_FogColor", 4, to -> System.arraycopy(RenderSystem.getShaderFogColor(), 0, to, 0, 4));
		perDraw("fogColor", 3, to -> System.arraycopy(RenderSystem.getShaderFogColor(), 0, to, 0, 3));
		wholePerDraw("fogMode", () -> fogDensity() < 0 ? 0x2601 : 0x0801);
		wholePerDraw("fogShape", () -> RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? 1 : 0);
		values.put("atlasSize", UniformValue.ints(2, true, to -> AtlasSizes.size(RenderSystem.getShaderTexture(0), to)));
		values.put("gtextureSize", UniformValue.ints(2, true, to -> AtlasSizes.anySize(RenderSystem.getShaderTexture(0), to)));
		values.put("blendFunc", UniformValue.ints(4, true, Blending::current));
	}

	/** The fog of old versions in water, negative anywhere else */
	private static float fogDensity() {
		if (GAME.gameRenderer.getMainCamera().getFluidInCamera() != FogType.WATER) {
			return -1;
		}
		if (!(GAME.gameRenderer.getMainCamera().getEntity() instanceof LocalPlayer player)) {
			return 0.05F;
		}
		float vision = player.getWaterVision();
		return 0.05F - vision * vision * 0.03F
				+ (player.level().getBiome(player.blockPosition()).is(BiomeTags.HAS_CLOSER_WATER_FOG) ? 0.005F : 0);
	}
}
