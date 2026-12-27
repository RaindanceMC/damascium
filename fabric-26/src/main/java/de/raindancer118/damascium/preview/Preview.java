package de.raindancer118.damascium.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.mixin.preview.ParticleEngineAccessor;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.Shading;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.CameraType;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.stats.StatsCounter;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.LevelChunk;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A landscape in the window next to the settings, drawn by the game itself, so that every setting looks there like it does in a world. It
 * is a still picture: as long as nobody changes anything, nothing gets drawn.
 */
public final class Preview {
	/** Shader packs mix the last pictures into the next, and get used to the light. */
	private static final int SETTLING = 48;
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** For this long the last picture stays, after that an unfinished one is better than none. */
	private static final long HOLD_NANOS = 400_000_000;
	/** What is beside the picture, but close enough to matter for its edge. */
	private static final double MARGIN = 40;
	/** For so many pictures nothing new has to come up. */
	private static final int SAME = 5;
	private static final long ARRIVAL_NANOS = 3_000_000;

	/** Where the window begins, as a part of the width of the screen. What is left of it is covered. */
	private static double edge;
	private static Preview shown;
	private static boolean isBroken;
	private static boolean isDrawing;

	private final Minecraft game = Minecraft.getInstance();
	private final CompletableFuture<Registries> registries;
	private final Queue<LevelChunk> built = new ConcurrentLinkedQueue<>();
	private final LongOpenHashSet asked = new LongOpenHashSet();
	/** Chunks that have been asked for and are not in the level yet. */
	private int missing;
	private Renderers renderers;
	private ParticleEngine particles;
	private SceneLevel level;
	private LocalPlayer player;
	private MultiPlayerGameMode mode;
	private Engine engine;
	private Props props;
	/** The last one that is worth showing. */
	private RenderTarget picture;
	private boolean isPictureThere;
	private Stage stage = Stage.DAY;
	/** Something has changed since the last whole picture. */
	private boolean isDue = true;
	private boolean isRebuildDue;
	private long changed = System.nanoTime();
	/** How many more pictures it takes until nothing in them changes any more. */
	private int settling;
	/** What Minecraft's renderer drew last, and for how many pictures it was as much. */
	private int sections;
	private int sameFor;
	private volatile boolean isClosed;

	private Preview() {
		var connection = game.getConnection();
		registries = connection != null ? CompletableFuture.completedFuture(new Registries(connection.registryAccess(), null))
				: Registries.load();
	}

	/**
	 * @return whether there can be one. Distant Horizons would draw the hills of the world into it, and a shader pack remembers the last
	 * pictures of that
	 */
	public static boolean isPossible() {
		return !isBroken && (Minecraft.getInstance().level == null || !Shading.isOn() && !Platform.isLoaded("distanthorizons"));
	}

	/** Whether the game believes to be in the preview at the moment. */
	public static boolean isDrawing() {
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
	public static void center(Matrix4f projection) {
		if (edge > 0) {
			projection.translateLocal((float) edge, 0, 0);
		}
	}

	/** For a setting that shows best at night, or in the rain. */
	public static void stage(Stage stage) {
		if (shown != null && shown.stage != stage) {
			shown.stage = stage;
			changed();
		}
	}

	public static void rebuild() {
		if (shown != null && !isDrawing) {
			shown.isRebuildDue = true;
			changed();
		}
	}

	/** @return with its first row at the bottom, or null as long as there is nothing to show */
	public static GpuTextureView picture() {
		return shown == null || !shown.isPictureThere ? null : shown.picture.getColorTextureView();
	}

	/** @return whether the picture shows everything the way it is set now */
	public static boolean isFinished() {
		return shown == null || shown.isPictureThere && !shown.isDue && shown.settling <= 0;
	}

	public static boolean coversWorld() {
		return picture() != null && Minecraft.getInstance().level != null;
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
			Renderers.recover();
			LOG.warn("Cannot show the preview, probably because of another mod", failure);
			close();
		}
	}

	private void advance() {
		if (!isDue && settling <= 0 && !Shading.isWorking()) {
			return;
		}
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
			resize(width, height);
		}
		if (game.level == null && Shading.isWorking()) {
			// In a world its own pictures do that
			isDue |= Shading.isBehind();
			within(Shading::update);
		}
		if (isDue) {
			ask();
			settling = Shading.isOn() ? SETTLING : 0;
		}
		if (isDue || settling > 0) {
			renderers.takeClouds(Renderers.of(game));
			within(this::draw);
		}
	}

	private void resize(int width, int height) {
		if (picture != null) {
			picture.destroyBuffers();
		}
		picture = Renderers.picture(width, height);
		isPictureThere = false;
	}

	private void start(Registries registries) {
		registries.describeItems();
		var world = GameState.of(game);
		renderers = Renderers.create(game);
		// New renderers leave their own fog behind, which is gone when they are closed
		world.apply(game);
		var connection = SceneConnection.of(registries.all());
		level = new SceneLevel(connection, new Scene(), renderers.extractor());
		particles = new ParticleEngine(level, ((ParticleEngineAccessor) game.particleEngine).damascium$resources());
		player = new LocalPlayer(game, level, connection, new StatsCounter(), new ClientRecipeBook(),
				Input.EMPTY, false, null, new ItemActivation()) {
			@Override
			public boolean isSpectator() {
				return true;
			}
		};
		mode = new MultiPlayerGameMode(game, connection);
		player.setId(1);
		player.snapTo(0.5, Scene.CAMERA_Y - player.getEyeHeight(), 0.5, Scene.YAW, Scene.PITCH);
		player.setOldPosAndRot();
		within(() -> {
			mode.setLocalMode(GameType.SPECTATOR);
			// Who flies sees more
			player.getAbilities().flying = false;
			props = new Props(level);
			renderers.look(level, player);
		});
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
						&& asked.add(ChunkPos.pack(x, z))) {
					wanted.add(new ChunkPos(x, z));
				}
			}
		}
		wanted.sort(Comparator.comparingInt(place -> place.x() * place.x() + place.z() * place.z()));
		missing += wanted.size();
		for (var place : wanted) {
			Util.backgroundExecutor().execute(() -> {
				if (!isClosed) {
					built.add(level.build(place.x(), place.z()));
				}
			});
		}
	}

	private void draw() {
		if (isRebuildDue) {
			isRebuildDue = false;
			renderers.rebuild();
		}
		takeBuilt();
		level.light(stage.time, stage.rain);
		props.live(game);
		renderers.draw(game);
		boolean isWhole = missing == 0 && isBuilt() && !Shading.isBehind();
		if (isWhole || System.nanoTime() - changed > HOLD_NANOS) {
			renderers.copyTo(picture);
			isPictureThere = true;
		}
		isDue = !isWhole;
		if (isWhole) {
			settling--;
		}
		renderers.endFrame();
	}

	private void takeBuilt() {
		long end = System.nanoTime() + ARRIVAL_NANOS;
		LevelChunk chunk;
		while (System.nanoTime() < end && (chunk = built.poll()) != null) {
			level.add(chunk);
			missing--;
			if (Engine.current() != null) {
				Engine.current().chunkLoaded(chunk.getPos().x(), chunk.getPos().z());
			}
		}
	}

	private boolean isBuilt() {
		if (Engine.current() != null) {
			return Engine.current().isViewBuilt();
		}
		// Minecraft looks for sections on another thread, and only builds what it has found
		int found = renderers.finished();
		sameFor = found > 0 && found == sections ? sameFor + 1 : 0;
		sections = found;
		return sameFor >= SAME;
	}

	/** For this long the game believes to be in the preview. Everything that belongs to the world it is in comes back after that. */
	private void within(Runnable work) {
		var world = GameState.of(game);
		new GameState(level, player, mode, null, null, renderers, particles, engine, CameraType.FIRST_PERSON, 0,
				world.fog()).apply(game);
		isDrawing = true;
		try {
			work.run();
		} finally {
			isDrawing = false;
			engine = Engine.current();
			world.apply(game);
		}
	}

	private void free() {
		isClosed = true;
		if (level != null) {
			within(renderers::close);
		}
		if (picture != null) {
			picture.destroyBuffers();
			picture = null;
		}
		built.clear();
	}
}
