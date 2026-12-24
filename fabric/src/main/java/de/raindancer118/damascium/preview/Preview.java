package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.mixin.preview.CameraAccessor;
import de.raindancer118.damascium.mixin.preview.GameRendererAccessor;
import de.raindancer118.damascium.mixin.preview.LevelRendererAccessor;
import de.raindancer118.damascium.mixin.preview.MinecraftAccessor;
import de.raindancer118.damascium.mixin.preview.OptionsAccessor;
import de.raindancer118.damascium.mixin.preview.ParticleEngineAccessor;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.Shading;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A landscape in the window next to the settings, drawn by the game itself, so that every setting looks there like it does in a world. It
 * is a still picture: as long as nobody changes anything, nothing gets drawn.
 */
public final class Preview {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** For this long the last picture stays, after that an unfinished one is better than none. */
	private static final long HOLD_NANOS = 400_000_000;
	/** Shader packs mix the last pictures into the next, and get used to the light. */
	private static final int SETTLING = 48;
	/** What is beside the picture, but close enough to matter for its edge */
	private static final double MARGIN = 40;
	/** For so many pictures nothing new has to come up. */
	private static final int SAME = 5;
	private static final long ARRIVAL_NANOS = 3_000_000;

	/** Where the window begins, as a part of the width of the screen. What is left of it is covered */
	private static double edge;
	private static Preview shown;
	private static boolean isBroken;
	private static boolean isDrawing;
	private static boolean areHillsAsking;
	/** Has buffers that Minecraft never frees, so there is only one. */
	private static LevelRenderer renderer;

	private final Minecraft game = Minecraft.getInstance();
	private final CompletableFuture<RegistryAccess.Frozen> registries;
	private final Queue<LevelChunk> built = new ConcurrentLinkedQueue<>();
	private final LongOpenHashSet asked = new LongOpenHashSet();
	private int missing;
	private SceneLevel level;
	private LocalPlayer player;
	private MultiPlayerGameMode mode;
	private Engine engine;
	private Props props;
	private Sparks particles = Sparks.NONE;
	private RenderTarget picture;
	private boolean isPictureThere;
	private Stage stage = Stage.DAY;
	private boolean isDue = true;
	private boolean isRebuildDue;
	private long changed = System.nanoTime();
	private int settling;
	private int sections;
	private int sameFor;
	private volatile boolean isClosed;

	private Preview() {
		var connection = game.getConnection();
		registries = connection != null ? CompletableFuture.completedFuture(connection.registryAccess())
				: CompletableFuture.supplyAsync(Preview::registries, Util.backgroundExecutor());
	}

	/** What a server would send, from the game's own files. */
	private static RegistryAccess.Frozen registries() {
		try (var files = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()))) {
			var fixed = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
			var loaded = RegistryDataLoader.load(files, fixed, RegistryDataLoader.SYNCHRONIZED_REGISTRIES);
			return new RegistryAccess.ImmutableRegistryAccess(java.util.stream.Stream.concat(fixed.registries(), loaded.registries()))
					.freeze();
		}
	}

	/** @return whether there can be one. In a world with a shader pack there cannot, the pack remembers the last pictures of that */
	public static boolean isPossible() {
		return !isBroken
				&& (Minecraft.getInstance().level == null || !Shading.isOn() && (areHillsAsking || !Platform.isLoaded("distanthorizons")));
	}

	/** Whether the game believes to be in the preview at the moment */
	public static boolean isDrawing() {
		return isDrawing;
	}

	/** Distant Horizons asks before it draws. What it knows belongs to the world that the player is in. */
	public static boolean keepsHillsOut() {
		areHillsAsking = true;
		return isDrawing;
	}

	public static void open() {
		if (shown == null && isPossible()) {
			shown = new Preview();
		}
	}

	public static void close() {
		if (shown != null) {
			var closing = shown;
			shown = null;
			closing.free();
		}
	}

	/** Somebody changed a setting, or something else that can be seen. */
	public static void changed() {
		if (shown != null) {
			shown.isDue = true;
			shown.changed = System.nanoTime();
		}
	}

	/** @param part of the screen that something else covers, from the left */
	public static void covered(double part) {
		if (edge != part) {
			edge = part;
			changed();
		}
	}

	/**
	 * The middle of the picture belongs into the middle of the window, else everything in it would be seen from the side. The same goes for
	 * the world.
	 */
	public static Matrix4f center(Matrix4f projection) {
		return edge > 0 ? new Matrix4f().translation((float) edge, 0, 0).mul(projection) : projection;
	}

	/** For a setting that shows best at night, or in the rain. */
	public static void stage(Stage stage) {
		if (shown != null && shown.stage != stage) {
			shown.stage = stage;
			changed();
		}
	}

	public static void rebuild() {
		if (shown != null && Minecraft.getInstance().levelRenderer != renderer) {
			shown.isRebuildDue = true;
			changed();
		}
	}

	/** @return a texture with its first row at the bottom, or 0 as long as there is nothing to show */
	public static int picture() {
		return shown == null || !shown.isPictureThere ? 0 : shown.picture.getColorTextureId();
	}

	/** @return whether the picture shows everything the way it is set now */
	public static boolean isFinished() {
		return shown == null || shown.isPictureThere && !shown.isDue && shown.settling <= 0;
	}

	public static boolean coversWorld() {
		return picture() != 0 && Minecraft.getInstance().level != null;
	}

	/** Before the frame begins. */
	public static void frame() {
		if (shown == null) {
			return;
		}
		if (!isPossible()) {
			close();
			return;
		}
		try {
			shown.advance();
		} catch (RuntimeException | LinkageError failure) {
			isBroken = true;
			LOG.warn("Cannot show the preview, probably because of another mod", failure);
			close();
		}
	}

	private void advance() {
		if (level == null) {
			if (!registries.isDone()) {
				return;
			}
			start(registries.join());
		}
		int width = game.getWindow().getWidth();
		int height = game.getWindow().getHeight();
		if (width == 0 || height == 0) {
			return;
		}
		if (picture == null || picture.width != width || picture.height != height) {
			if (picture != null) {
				picture.destroyBuffers();
				within(() -> renderer.resize(width, height));
			}
			picture = new TextureTarget(width, height, false, Minecraft.ON_OSX);
			picture.setFilterMode(GL11C.GL_LINEAR);
			isPictureThere = false;
			changed();
		}
		if (game.level == null && Shading.isBehind()) {
			// In a world its own pictures do that
			within(Shading::update);
			isDue = true;
		}
		if (isDue) {
			ask();
			settling = Shading.isOn() ? SETTLING : 1;
		}
		if (isDue || settling > 0) {
			within(this::draw);
		}
	}

	private void start(RegistryAccess.Frozen registries) {
		if (renderer == null) {
			renderer = new LevelRenderer(game, game.getEntityRenderDispatcher(), game.getBlockEntityRenderDispatcher(),
					game.renderBuffers());
		}
		var connection = SceneConnection.of(registries);
		var scene = new Scene();
		level = new SceneLevel(connection, scene, renderer);
		player = new LocalPlayer(game, level, connection, new StatsCounter(), new ClientRecipeBook(), false, false) {
			@Override
			public boolean isSpectator() {
				// Shader packs would draw the shadow of somebody who floats
				return true;
			}
		};
		mode = new MultiPlayerGameMode(game, connection);
		// The camera adds no height of its own here
		player.moveTo(0.5, Scene.CAMERA_Y, 0.5, Scene.YAW, Scene.PITCH);
		player.setOldPosAndRot();
		props = new Props(level);
		within(() -> renderer.setLevel(level));
	}

	/** Everything that can be in the picture, the closest first. */
	private void ask() {
		int distance = Math.min(game.options.renderDistance().get(), Engine.farthest()) + 1;
		double open = (1 - edge) * Math.tan(Math.toRadians(game.options.fov().get()) / 2) * game.getWindow().getWidth()
				/ game.getWindow().getHeight();
		var wanted = new ArrayList<ChunkPos>();
		for (int z = -distance; z <= distance; z++) {
			for (int x = -distance; x <= distance; x++) {
				double blockX = (x << 4) + 8;
				double blockZ = (z << 4) + 8;
				double ahead = Scene.ahead(blockX, blockZ);
				double aside = Math.abs(Scene.right(blockX, blockZ));
				if (ahead > -MARGIN && aside < Math.max(0, ahead) * open + MARGIN && x * x + z * z <= (distance + 1) * (distance + 1)
						&& asked.add(ChunkPos.asLong(x, z))) {
					wanted.add(new ChunkPos(x, z));
				}
			}
		}
		wanted.sort(Comparator.comparingInt(at -> at.x * at.x + at.z * at.z));
		missing += wanted.size();
		for (var at : wanted) {
			Util.backgroundExecutor().execute(() -> {
				if (!isClosed) {
					built.add(level.build(at.x, at.z));
				}
			});
		}
	}

	private void draw() {
		if (isRebuildDue) {
			isRebuildDue = false;
			renderer.allChanged();
		}
		long begin = System.nanoTime();
		LevelChunk chunk;
		while (System.nanoTime() - begin < ARRIVAL_NANOS && (chunk = built.poll()) != null) {
			level.add(chunk);
			missing--;
			renderer.onChunkLoaded(chunk.getPos());
		}
		if (Minecraft.useShaderTransparency() != (renderer.getTranslucentTarget() != null)) {
			renderer.graphicsChanged();
			if (Minecraft.useShaderTransparency()) {
				// Without this one Minecraft forgets to go back to the picture after clearing the others
				renderer.initOutline();
			}
		}
		var target = game.getMainRenderTarget();
		target.bindWrite(true);
		if (isDue) {
			level.setDayTime(stage.time);
			level.setRainLevel(stage.rain);
			props.live(game, player);
		}
		game.gameRenderer.lightTexture().tick();
		game.getProfiler().push("preview");
		game.gameRenderer.renderLevel(DeltaTracker.ONE);
		game.getProfiler().pop();
		renderer.doEntityOutline();
		boolean isWhole = missing == 0 && isBuilt() && !Shading.isLoading();
		if (isWhole || System.nanoTime() - changed > HOLD_NANOS) {
			copy(target, picture);
			isPictureThere = true;
		}
		target.bindWrite(true);
		if (isWhole) {
			isDue = false;
			settling--;
		}
	}

	private boolean isBuilt() {
		if (Engine.current() != null) {
			return Engine.current().isViewBuilt();
		}
		// Minecraft looks for sections on another thread, and only builds what it has found
		int found = renderer.countRenderedSections();
		sameFor = found > 0 && found == sections && renderer.hasRenderedAllSections() ? sameFor + 1 : 0;
		sections = found;
		return sameFor >= SAME;
	}

	private static void copy(RenderTarget from, RenderTarget to) {
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, GL11C.GL_COLOR_BUFFER_BIT,
				GL11C.GL_NEAREST);
	}

	/** For this long the game believes to be in the preview. Everything that belongs to the world it is in comes back after that. */
	private void within(Runnable work) {
		var gameRenderer = game.gameRenderer;
		var minecraft = (MinecraftAccessor) game;
		var view = (GameRendererAccessor) gameRenderer;
		var camera = (CameraAccessor) gameRenderer.getMainCamera();
		var sparks = (ParticleEngineAccessor) game.particleEngine;
		int serverDistance = ((OptionsAccessor) game.options).damascium$serverRenderDistance();
		var levelBefore = game.level;
		var playerBefore = game.player;
		var modeBefore = game.gameMode;
		var entityBefore = game.cameraEntity;
		var hitBefore = game.hitResult;
		var pickedBefore = game.crosshairPickEntity;
		var rendererBefore = game.levelRenderer;
		var engineBefore = Engine.current();
		var angleBefore = game.options.getCameraType();
		float fov = view.damascium$fov();
		float oldFov = view.damascium$oldFov();
		float height = camera.damascium$eyeHeight();
		float oldHeight = camera.damascium$eyeHeightOld();
		boolean hand = gameRenderer.renderHand;
		boolean outline = view.damascium$drawsOutline();
		var particlesBefore = particles.swap(sparks, level);
		game.level = level;
		game.player = player;
		game.gameMode = mode;
		game.cameraEntity = player;
		game.crosshairPickEntity = null;
		minecraft.damascium$levelRenderer(renderer);
		Engine.show(engine);
		game.options.setCameraType(CameraType.FIRST_PERSON);
		game.options.setServerRenderDistance(0);
		view.damascium$fov(1);
		view.damascium$oldFov(1);
		camera.damascium$eyeHeight(0);
		camera.damascium$eyeHeightOld(0);
		gameRenderer.setRenderHand(false);
		gameRenderer.setRenderBlockOutline(false);
		isDrawing = true;
		try {
			work.run();
		} finally {
			isDrawing = false;
			engine = Engine.current();
			Engine.show(engineBefore);
			particles = particlesBefore.swap(sparks, levelBefore);
			game.level = levelBefore;
			game.player = playerBefore;
			game.gameMode = modeBefore;
			game.cameraEntity = entityBefore;
			game.hitResult = hitBefore;
			game.crosshairPickEntity = pickedBefore;
			minecraft.damascium$levelRenderer(rendererBefore);
			game.options.setCameraType(angleBefore);
			game.options.setServerRenderDistance(serverDistance);
			view.damascium$fov(fov);
			view.damascium$oldFov(oldFov);
			camera.damascium$eyeHeight(height);
			camera.damascium$eyeHeightOld(oldHeight);
			gameRenderer.setRenderHand(hand);
			gameRenderer.setRenderBlockOutline(outline);
			game.getEntityRenderDispatcher().setLevel(levelBefore);
			game.getBlockEntityRenderDispatcher().setLevel(levelBefore);
			gameRenderer.lightTexture().tick();
			if (levelBefore == null) {
				gameRenderer.getMainCamera().reset();
			} else if (coversWorld()) {
				// Nobody else does it then, and the ears are where the camera is
				var eyes = entityBefore == null ? playerBefore : entityBefore;
				float moment = levelBefore.tickRateManager().isEntityFrozen(eyes) ? 1 : game.getTimer().getGameTimeDeltaPartialTick(true);
				gameRenderer.getMainCamera().setup(levelBefore, eyes, !angleBefore.isFirstPerson(), angleBefore.isMirrored(), moment);
			}
			RenderSystem.viewport(0, 0, game.getWindow().getWidth(), game.getWindow().getHeight());
		}
	}

	/** The particles of one of the two worlds, while the other one has its turn */
	private record Sparks(Map<ParticleRenderType, Queue<Particle>> flying, List<Particle> waiting, List<TrackingEmitter> emitters) {
		static final Sparks NONE = new Sparks(Map.of(), List.of(), List.of());

		/**
		 * Puts them into the engine.
		 * @return those that were in there
		 */
		Sparks swap(ParticleEngineAccessor engine, ClientLevel level) {
			var before = new Sparks(new IdentityHashMap<>(engine.damascium$particles()), List.copyOf(engine.damascium$waiting()),
					List.copyOf(engine.damascium$emitters()));
			engine.damascium$particles().clear();
			engine.damascium$particles().putAll(flying);
			engine.damascium$waiting().clear();
			engine.damascium$waiting().addAll(waiting);
			engine.damascium$emitters().clear();
			engine.damascium$emitters().addAll(emitters);
			engine.damascium$level(level);
			return before;
		}
	}

	private void free() {
		isClosed = true;
		if (level != null) {
			within(() -> {
				renderer.setLevel(null);
				var targets = (LevelRendererAccessor) renderer;
				targets.damascium$freeTargets();
				if (targets.damascium$outline() != null) {
					targets.damascium$outline().close();
					targets.damascium$outline(null);
					targets.damascium$outlineTarget(null);
				}
			});
		}
		if (picture != null) {
			picture.destroyBuffers();
			picture = null;
		}
		built.clear();
	}
}
