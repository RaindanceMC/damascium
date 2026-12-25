package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FarLook;
import de.raindancer118.damascium.engine.ScaledWorld;
import de.raindancer118.damascium.helpers.Rings;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.Haze;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the shaders of a pack may ask about the world and the picture, together with the other uniforms: {@link PlayerUniforms},
 * {@link BiomeUniforms}, {@link SmoothUniforms} and {@link DrawUniforms}.
 *
 * <p>Names and meaning come from OptiFine's documentation and from Iris (package uniforms, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class WorldUniforms {
	static final int TICKS_PER_DAY = 24000;

	private static final Minecraft GAME = Minecraft.getInstance();
	/** Then the number of the frame starts again. Many small numbers divide it, so patterns that repeat go on. */
	private static final int FRAMES = 720720;
	/** In seconds, then the time starts again. */
	private static final float LONGEST_TIME = 3600;
	/** Beyond this the positions get too large for shaders and start again. In blocks. */
	private static final double WALK_RANGE_BLOCKS = 30000;
	private static final double JUMP_RANGE_BLOCKS = 1000;
	private static final int SECONDS_PER_DAY = 24 * 60 * 60;
	private static final int NANOS_PER_MILLI = 1_000_000;
	/** From the camera, as packs expect it. */
	private static final float SUN_DISTANCE = 100;

	/** Of the effect in the deep dark, known before the picture begins. */
	static float darkness;

	private final UniformTable table = new UniformTable();
	final Map<String, UniformValue> values = table.values;
	/** What the draw at hand is about. */
	final DrawUniforms draw = new DrawUniforms();
	final SmoothedValues smoothed = new SmoothedValues(this::frameTime);
	private final BiomeUniforms biome = new BiomeUniforms();
	private final Directives directives;
	/** Those that some program asks for and that are the same for a whole picture. */
	private UniformValue[] followed = {};

	/** Grows with each picture. */
	int picture;
	private int frame;
	/** Both in seconds. */
	float frameTime;
	float time;
	/** When the last picture began, 0 before the first one. */
	private long beganAt;
	float partialTick;
	/** Of the camera and without the projection of the hand. */
	final Matrix4f view = new Matrix4f();
	final Matrix4f projection = new Matrix4f();
	private final Matrix4f previousView = new Matrix4f();
	private final Matrix4f previousProjection = new Matrix4f();
	final Distance distance = new Distance();
	Matrix4f shadowView = new Matrix4f();
	final KeptShadow keptShadow;
	final Matrix4f shadowProjection;
	private Vec3 camera = Vec3.ZERO;
	private Vec3 previousCamera = Vec3.ZERO;
	/** The camera, but shifted along x and z so that it stays close to zero. */
	private double[] position = new double[3];
	private double[] previousPosition = new double[3];
	private final double[] shift = new double[3];

	/** @param shadowPictures how many pictures a map of the shadows may serve */
	WorldUniforms(Directives directives, PackIds packIds, boolean hasOldHandLight, int shadowPictures) {
		this.directives = directives;
		keptShadow = new KeptShadow(shadowPictures);
		shadowProjection = LightView.projection(directives);
		addCamera();
		addMatrices();
		addLook();
		addTime();
		new PlayerUniforms(this, packIds, hasOldHandLight).addTo(table);
		biome.addTo(table);
		addDimension();
		new SmoothUniforms(this, biome, directives).addTo(table);
		draw.addTo(table);
	}

	/** Before the first picture: the pictures go on where another version of the same pack has stopped. */
	void continueFrom(WorldUniforms before) {
		smoothed.continueFrom(before.smoothed);
		frame = before.frame;
		time = before.time;
		beganAt = before.beganAt;
		view.set(before.view);
		projection.set(before.projection);
		distance.projection.set(before.distance.projection);
		camera = before.camera;
		position = before.position;
		System.arraycopy(before.shift, 0, shift, 0, shift.length);
	}

	private float frameTime() {
		return frameTime;
	}

	/** To be called when all programs are there, what none of them asks for does not have to follow the game. */
	void followWanted() {
		followed = values.values().stream().filter(value -> value.isWanted && !value.perDraw).toArray(UniformValue[]::new);
	}

	/** To be called at the start of each picture, before the first program runs. */
	void begin(float partialTick, Matrix4f view, Matrix4f projection) {
		this.partialTick = partialTick;
		picture++;
		frame = (frame + 1) % FRAMES;
		moveClock();
		previousView.set(this.view);
		previousProjection.set(this.projection);
		this.view.set(view);
		this.projection.set(projection);
		distance.begin(partialTick, projection);
		moveCamera();
		shadowView = keptShadow.next(LightView.view(directives, sunAngle(), camera.x, camera.y, camera.z), camera, beganAt);
		biome.begin();
		for (var value : followed) {
			value.refresh(picture);
		}
	}

	private void moveClock() {
		long now = System.nanoTime();
		// In whole milliseconds
		frameTime = beganAt == 0 ? 0 : (now - beganAt) / NANOS_PER_MILLI / 1000F;
		beganAt = now;
		time += frameTime;
		if (time >= LONGEST_TIME) {
			time = 0;
		}
	}

	/** Shaders count in floats, so the position they get starts again every now and then, for both pictures at once. */
	private void moveCamera() {
		previousCamera = camera;
		camera = GAME.gameRenderer.getMainCamera().getPosition();
		var next = new double[] {camera.x + shift[0], camera.y, camera.z + shift[2]};
		previousPosition = position;
		position = next;
		for (int i = 0; i < 3; i += 2) {
			if (Math.abs(position[i]) > WALK_RANGE_BLOCKS || Math.abs(position[i] - previousPosition[i]) > JUMP_RANGE_BLOCKS) {
				double back = position[i] - position[i] % WALK_RANGE_BLOCKS;
				shift[i] -= back;
				position[i] -= back;
				previousPosition[i] -= back;
			}
		}
	}

	private static ClientLevel level() {
		return GAME.level;
	}

	Vec3 camera() {
		return camera;
	}

	/** Where the camera is for shaders. Together with {@link #previousPosition} it tells how far it has moved. */
	double[] position() {
		return position;
	}

	double[] previousPosition() {
		return previousPosition;
	}

	private float skyAngle() {
		return GAME.level.getTimeOfDay(partialTick);
	}

	/** 0 at sunrise, 0.25 at noon. */
	float sunAngle() {
		float angle = skyAngle();
		return angle < 0.75F ? angle + 0.25F : angle - 0.75F;
	}

	private boolean isSunUp() {
		return sunAngle() <= 0.5F;
	}

	/** Where the sun or the moon stands, whichever throws the shadows, from the camera and in the axes of the world. */
	Vector3f towardsLight() {
		return LightView.place(new Matrix4f(), directives.sunPathRotation, skyAngle(), isSunUp() ? 1 : -1);
	}

	/** @param distance negative for the moon, which is always on the other side */
	private Vector3f sunInView(float distance) {
		return LightView.place(view, directives.sunPathRotation, skyAngle(), distance);
	}

	/** @param fixed whether the time stands still in dimensions that have only one */
	static int dayTime(boolean fixed) {
		long now = level().getDayTime() % TICKS_PER_DAY;
		return (int) (fixed ? level().dimensionType().fixedTime().orElse(now) : now);
	}

	/** How strong the rain is, 0 to 1. */
	float rain() {
		return Math.clamp(level().getRainLevel(partialTick), 0, 1);
	}

	private void addCamera() {
		table.number("near", () -> 0.05F);
		table.number("far", distance::end);
		table.floats("cameraPosition", 3, to -> copy(position, to));
		table.floats("previousCameraPosition", 3, to -> copy(previousPosition, to));
		table.number("eyeAltitude", () -> position[1]);
		table.ints("cameraPositionInt", 3, to -> floor(camera, to));
		table.ints("previousCameraPositionInt", 3, to -> floor(previousCamera, to));
		table.vector("cameraPositionFract", () -> fraction(camera));
		table.vector("previousCameraPositionFract", () -> fraction(previousCamera));
		table.number("resolutionScale", ScaledWorld::scale);
		table.number("viewWidth", () -> GAME.getMainRenderTarget().width);
		table.number("viewHeight", () -> GAME.getMainRenderTarget().height);
		table.number("aspectRatio", () -> (float) GAME.getMainRenderTarget().width / GAME.getMainRenderTarget().height);
		table.flag("firstPersonCamera", () -> GAME.options.getCameraType().isFirstPerson());
		table.vector("eyePosition", WorldUniforms::eyes);
		table.vector("relativeEyePosition", () -> camera.subtract(eyes()));
		table.vector("playerLookVector",
				() -> GAME.getCameraEntity() instanceof LivingEntity living ? living.getViewVector(partialTick) : Vec3.ZERO);
		table.vector("playerBodyVector", () -> GAME.getCameraEntity().getForward());
		table.number("dhNearPlane", () -> distance.near);
		table.number("dhFarPlane", () -> distance.far);
		table.integer("dhRenderDistance", () -> distance.hazyReach(Settings.get().horizonHaze));
	}

	/** What the texts of FarLook ask for, and {@link de.raindancer118.damascium.shaders.Haze}. */
	private void addLook() {
		var settings = Settings.get();
		table.floats("damascium_Grade", 4,
				to -> FarLook.grade(settings, GAME.options.getEffectiveRenderDistance() * SectionPos.SECTION_SIZE, to));
		table.floats("damascium_Water", 2, to -> FarLook.water(settings, to));
		for (int i = 0; i < FarLook.WAVES; i++) {
			int size = i;
			table.floats("damascium_Wave" + size, 4, to -> FarLook.wave(settings, true, size, camera, to));
		}
		for (int i = 0; i < Rings.MATRICES; i++) {
			int number = i;
			table.floats("damasciumRings" + number, 16, to -> Rings.fill(number, camera, partialTick, to));
		}
		table.number(Haze.REACH, () -> FarLook.hazeReach(settings));
		table.number(Haze.START, () -> FarLook.hazeStart(settings));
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

	private void addMatrices() {
		table.matrix("gbufferModelView", () -> view);
		table.inverse("gbufferModelViewInverse", () -> view);
		table.matrix("gbufferPreviousModelView", () -> previousView);
		table.matrix("gbufferProjection", () -> projection);
		table.inverse("gbufferProjectionInverse", () -> projection);
		table.matrix("gbufferPreviousProjection", () -> previousProjection);
		table.matrix("dhProjection", () -> distance.projection);
		table.matrix("dhPreviousProjection", () -> distance.previousProjection);
		table.inverse("dhProjectionInverse", () -> distance.projection);
		table.matrix("shadowModelView", () -> shadowView);
		table.inverse("shadowModelViewInverse", () -> shadowView);
		table.matrix("shadowProjection", () -> shadowProjection);
		table.inverse("shadowProjectionInverse", () -> shadowProjection);
		table.direction("sunPosition", () -> sunInView(SUN_DISTANCE));
		table.direction("moonPosition", () -> sunInView(-SUN_DISTANCE));
		table.direction("shadowLightPosition", () -> sunInView(isSunUp() ? SUN_DISTANCE : -SUN_DISTANCE));
		table.direction("upPosition", () -> view.transformDirection(new Vector3f(0, SUN_DISTANCE, 0)));
	}

	private void addTime() {
		table.integer("frameCounter", () -> frame);
		table.number("frameTime", () -> frameTime);
		table.number("frameTimeCounter", () -> time);
		table.integer("worldTime", () -> dayTime(level().dimension() != Level.END && level().dimension() != Level.NETHER));
		table.integer("worldDay", () -> (int) (level().getDayTime() / TICKS_PER_DAY));
		table.integer("moonPhase", () -> level().getMoonPhase());
		table.number("sunAngle", this::sunAngle);
		table.number("shadowAngle", () -> LightView.shadowAngle(sunAngle()));
		table.number("cloudTime", () -> (GAME.levelRenderer.ticks + partialTick) * 0.03F);
		table.ints("currentDate", 3, to -> {
			var now = LocalDateTime.now();
			to[0] = now.getYear();
			to[1] = now.getMonthValue();
			to[2] = now.getDayOfMonth();
		});
		table.ints("currentTime", 3, to -> {
			var now = LocalDateTime.now();
			to[0] = now.getHour();
			to[1] = now.getMinute();
			to[2] = now.getSecond();
		});
		table.ints("currentYearTime", 2, to -> {
			var now = LocalDateTime.now();
			to[0] = (now.getDayOfYear() - 1) * SECONDS_PER_DAY + now.toLocalTime().toSecondOfDay();
			to[1] = now.toLocalDate().lengthOfYear() * SECONDS_PER_DAY - to[0];
		});
	}

	private void addDimension() {
		table.integer("bedrockLevel", () -> level().dimensionType().minY());
		table.number("cloudHeight", () -> level().effects().getCloudHeight());
		table.integer("heightLimit", () -> level().dimensionType().height());
		table.integer("logicalHeightLimit", () -> level().dimensionType().logicalHeight());
		table.flag("hasCeiling", () -> level().dimensionType().hasCeiling());
		table.flag("hasSkylight", () -> level().dimensionType().hasSkyLight());
		table.number("ambientLight", () -> level().dimensionType().ambientLight());
		table.number("rainStrength", this::rain);
		table.number("thunderStrength", () -> Math.clamp(level().getThunderLevel(partialTick), 0, 1));
		// The End has its flashes since Minecraft 1.21.9
		table.number("endFlashIntensity", () -> 0);
		table.vector("skyColor", () -> level().getSkyColor(GAME.getCameraEntity().position(), partialTick));
		table.floats("lightningBoltPosition", 4, this::findLightning);
		table.integer("currentColorSpace", () -> Settings.get().colorSpace);
	}

	/** @param to gets the way from the camera to any bolt of lightning and a 1, or only zeros without one */
	private void findLightning(float[] to) {
		Arrays.fill(to, 0);
		if (GAME.options.hideLightningFlash().get()) {
			// For some players flashes are more than unpleasant, so packs do not get to know of any
			return;
		}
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
	}
}
