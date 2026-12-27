package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL30C.*;

import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.LiveOptions;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.StandardMacros;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.LongStream;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.lwjgl.opengl.GL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The shader pack that is drawn with, if any: chooses it, brings it onto the screen and goes on without it when it is broken. */
public final class Shading {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** The version that packs take us for. */
	private static final String IRIS = "1.8.8";
	/** Between two of these the loading screen moves on. */
	private static final long STEP_NANOS = 25_000_000;
	/** The same while the pack is still drawn with as it was, nobody should notice it then. */
	private static final long STEP_ASIDE_NANOS = 3_000_000;
	/** New options are left alone for this long, a slider that is being moved has the next one soon. */
	private static final long SETTLING_NANOS = 120_000_000;
	private static final int PROBLEM_LINES = 4;

	/** Null while nobody can draw the terrain with a pack. */
	private static TerrainPasses.Inputs terrainInputs;
	/** Null until somebody asks. */
	private static String selected;
	/** Both are null without a pack, or until it is ready. */
	private static ShaderPack pack;
	private static Pipeline pipeline;
	/** Why the chosen pack does not run, null if it does. */
	private static String problem;
	/** Whether the pack that is drawn with may not be the chosen one any more. */
	private static boolean isOutdated = true;
	/** Whether Distant Horizons draws, packs are compiled for one of both. */
	private static boolean isDistant;
	/** The pack whose options were changed since the player opened its settings, null if there is none. */
	private static String changed;
	/** Whether the chosen pack has to be translated again for that. */
	private static boolean isOptionMissing;
	/** From when on, some of {@link System#nanoTime}. */
	private static long settledAt;
	/** The options whose sliders the player sees right now. */
	private static Set<String> watched = Set.of();
	/** Those that the pack in use tried to keep changeable, see {@link PendingPack#live}. */
	private static Set<String> drawnLive = Set.of();
	/** The chosen pack while it is not ready yet, null for none. */
	private static PendingPack upcoming;
	/** Whether the upcoming pack is the same with live options, and waits for the first of them to be moved. */
	private static boolean isSpare;
	/** Whether the upcoming pack is broken, so there is no point in getting it ready. */
	private static boolean isUpcomingBroken;
	/** The dimension of the last picture. */
	private static ResourceKey<Level> drawnDimension;
	/** What packs were last told about the maps of the resource packs. */
	private static Optional<String> surfaceFormat = Optional.empty();

	private Shading() {}

	// What a screen needs

	/** Ours first, then the zips and folders in the folder shaderpacks. */
	public static List<String> packs() {
		var packs = new ArrayList<>(List.of(PackConfig.OWN));
		if (Files.isDirectory(folder())) {
			try (var files = Files.list(folder())) {
				files.filter(file -> file.toString().endsWith(".zip") || Files.isDirectory(file.resolve("shaders")))
						.map(file -> file.getFileName().toString())
						.filter(name -> !name.equals(PackConfig.OWN))
						.sorted(String.CASE_INSENSITIVE_ORDER).forEach(packs::add);
			} catch (IOException broken) {
				LOG.warn("Cannot look into {}", folder(), broken);
			}
		}
		return packs;
	}

	public static Path folder() {
		return PackConfig.folder();
	}

	/** The name of the pack, an empty text without one. */
	public static String selected() {
		if (selected == null) {
			String wish = System.getProperty("damascium." + PackConfig.SELECTED);
			selected = wish == null ? PackConfig.selected() : wish;
		}
		return selected;
	}

	/** @param name one of {@link #packs}, an empty text for none. Counts from the next picture on. */
	public static void select(String name) {
		var last = name;
		if (last.isEmpty()) {
			last = selected().isEmpty() ? last() : selected();
		}
		selected = name;
		PackConfig.keep(selected, PackConfig.LAST, last);
		if (!name.isEmpty()) {
			Preparation.add(name);
		}
		reload();
	}

	/** The pack that was drawn with before there was none, an empty text if it is gone. */
	public static String last() {
		var last = PackConfig.note(PackConfig.LAST, "");
		return packs().contains(last) ? last : "";
	}

	/** Reads a pack on any thread. The caller closes it. */
	interface Opening {
		ShaderPack open() throws IOException;
	}

	/** Opens a pack to show its menu, options and profiles. The caller closes it. */
	public static ShaderPack open(String name) throws IOException {
		return opening(name, Set.of()).open();
	}

	/**
	 * Asks the graphics card and the game for everything that the pack wants to know.
	 * @param live options that should stay changeable
	 */
	static Opening opening(String name, Set<String> live) {
		var macros = StandardMacros.of(SharedConstants.getCurrentVersion().getName(), IRIS, system(), glGetString(GL_VERSION),
				glGetString(GL_SHADING_LANGUAGE_VERSION), glGetString(GL_VENDOR), glGetString(GL_RENDERER), extensions());
		BiomeUniforms.biomeMacros().forEach(macros::define);
		macros.define("MC_MIPMAP_LEVEL", String.valueOf(Minecraft.getInstance().options.mipmapLevels().get()));
		surfaceFormat = SurfaceMaps.format();
		surfaceFormat.ifPresent(format -> StandardMacros.addSurfaces(macros, format));
		if (Distance.isDrawn()) {
			macros.define(ShaderPack.DISTANT, "");
		}
		boolean hidesDistant = Distance.isOwn();
		// Other threads need the answer, also without any far terrain, but only this one can ask the graphics card
		FarTerrain.isPossible();

		// Neither the terrain nor the rest hands out patches
		var usable = EnumSet.complementOf(EnumSet.of(Feature.TESSELLATION_SHADERS));
		return () -> ShaderPack.open(PackConfig.place(name), ShaderPack.settings(PackConfig.options(name)), macros, usable, live,
				hidesDistant);
	}

	/** Changes options of a pack and keeps the others. The picture follows as fast as it can. */
	public static void change(String name, Map<String, String> changes) throws IOException {
		var options = new TreeMap<>(ShaderPack.settings(PackConfig.options(name)));
		options.putAll(changes);
		PackConfig.write(PackConfig.options(name), options);
		changed = name;
		if (name.equals(selected()) && !takes(changes)) {
			isOptionMissing = true;
			settledAt = System.nanoTime() + SETTLING_NANOS;
		}
	}

	/** @return false if a pack has to be translated for it that is not on its way yet */
	private static boolean takes(Map<String, String> changes) {
		if (upcoming != null) {
			upcoming.change(changes);
		}
		if (upcoming != null && !isSpare) {
			return true;
		}
		if (pack != null && pack.change(changes)) {
			return true;
		}
		boolean isComing = upcoming != null;
		isSpare = false;
		return isComing;
	}

	/** The player is done with the settings of a pack. */
	public static void apply() {
		if (changed != null && (changed.equals(selected()) || PackConfig.prepared().contains(changed))) {
			Preparation.add(changed);
		}
		changed = null;
		settledAt = System.nanoTime();
	}

	/**
	 * Gets a second version of the chosen pack ready whose picture can follow these options at once, see {@link LiveOptions}. It takes over
	 * when the first of them is changed.
	 * @param options empty once nobody can change them any more. Then the pack goes back to programs that have them written down
	 */
	public static void watch(Set<String> options) {
		if (watched.equals(options)) {
			return;
		}
		watched = Set.copyOf(options);
		if (isSpare) {
			cancel();
		}
		if (watched.isEmpty() && pack != null && !pack.live().names().isEmpty()) {
			isOptionMissing = true;
			settledAt = System.nanoTime();
		}
	}

	private static boolean wantsSpare() {
		return pipeline != null && upcoming == null && !isOptionMissing && !watched.isEmpty() && !watched.equals(drawnLive);
	}

	private static boolean areNewOptionsDue() {
		return isOptionMissing && System.nanoTime() - settledAt >= 0;
	}

	/** @param on whether a pack is prepared even while another one is chosen */
	static void setPrepared(String name, boolean on) {
		var names = new LinkedHashSet<>(PackConfig.prepared());
		if (on ? !names.add(name) : !names.remove(name)) {
			return;
		}
		PackConfig.keepPrepared(selected(), names);
		if (on) {
			Preparation.add(name);
		} else {
			Preparation.remove(name);
		}
	}

	/**
	 * Between two worlds: gets the chosen pack ready for the next one, so that nobody has to wait for it there.
	 * @param until when to stop
	 */
	public static void getReady(long until) {
		if (areNewOptionsDue() && pipeline == null) {
			reload();
		}
		if (isOutdated && pipeline != null) {
			close();
		}
		if (selected().isEmpty() || pipeline != null || isUpcomingBroken || !canDraw()) {
			return;
		}
		if (upcoming == null) {
			upcoming = new PendingPack(selected(), lastDimension(), Set.of());
		}
		try {
			upcoming.advance(until);
		} catch (IOException | RuntimeException broken) {
			// The next world tells what is wrong with it
			isUpcomingBroken = true;
		}
	}

	static String lastDimension() {
		return PackConfig.note(PackConfig.DIMENSION, "minecraft:overworld");
	}

	/** Reads everything again before the next picture, also after an error. */
	public static void reload() {
		Distance.isGivenUp = false;
		isOutdated = true;
		isOptionMissing = false;
		cancel();
	}

	/** Why the chosen pack does not run, null if it does. */
	public static String problem() {
		return problem;
	}

	/** The game loads its shaders or letters anew. */
	public static void forget() {
		Preparation.forget();
		SurfaceMaps.forget();
		if (upcoming != null) {
			// It may just be looking at them
			cancel();
			isOutdated = true;
		}
		if (pipeline != null) {
			pipeline.draws.forget();
			isOutdated |= !SurfaceMaps.format().equals(surfaceFormat);
		}
	}

	/** An atlas was put together, so nothing in it has to be where it was. */
	static void texturesChanged() {
		SurfaceMaps.forget();
		if (pipeline != null && pipeline.voxels != null) {
			pipeline.voxels.forgetTextures();
		}
	}

	/** Nothing of the world may stay in memory. */
	static void worldLeft() {
		if (pipeline != null && pipeline.voxels != null) {
			pipeline.voxels.forget();
		}
	}

	public static boolean isOn() {
		return pipeline != null;
	}

	/** Whether there is terrain of the mod Distant Horizons that the pack cannot draw, because this version of it is not known. */
	public static boolean lacksDistance() {
		return isOn() && Distance.isUnknown();
	}

	// What the rest of the renderer needs

	static TerrainPasses terrain() {
		return pipeline == null ? null : pipeline.terrain;
	}

	static void provide(TerrainPasses.Inputs inputs) {
		terrainInputs = inputs;
	}

	static TerrainPasses.Inputs terrainInputs() {
		return terrainInputs;
	}

	static Pipeline pipeline() {
		return pipeline;
	}

	/** Whether the light on a face goes by the normals of all its corners. Many packs take that of one corner for a whole triangle. */
	public static boolean roundsFaces() {
		return pipeline == null || pipeline.properties.hasSmoothNormals;
	}

	/** @return how far away the depth of the picture has to end, in blocks, or 0 if that is up to Minecraft */
	public static float endOfDepth() {
		return pipeline == null ? 0 : pipeline.world.distance.endOfDepth();
	}

	/** Whether the picture is not yet what the player chose, but another pack, none, or one with other options. */
	public static boolean isBehind() {
		return upcoming != null && !isSpare || isOptionMissing || isReplacing();
	}

	/** Whether {@link #update} has something to do. */
	public static boolean isWorking() {
		return isBehind() || wantsSpare() || isSpare && !upcoming.isDone();
	}

	/** Whether there is a pack to wait for before the next picture, so that whatever is made for the current one is lost. */
	public static boolean isReplacing() {
		return upcoming != null && pipeline == null || isOutdated && (pipeline != null || !selected().isEmpty());
	}

	/** Whether the chosen pack is not there yet, so there is nothing to show of the world. */
	public static boolean isLoading() {
		return upcoming != null && pipeline == null && Minecraft.getInstance().level != null;
	}

	/** @return how many of its programs are there */
	public static int done() {
		return upcoming.done();
	}

	/** @return how many programs it needs, 0 while that is not known yet */
	public static int total() {
		return upcoming.total();
	}

	/** Before each picture of the world, while nothing is being drawn. */
	public static void update() {
		if (!isOutdated && pack == null && problem == null && upcoming == null) {
			return;
		}
		if (!selected().isEmpty() && isDistant != Distance.isDrawn()) {
			isDistant = !isDistant;
			isOutdated = true;
		}
		if (isOutdated) {
			replace();
		} else if (pipeline != null) {
			checkPipeline();
		}
		if (areNewOptionsDue()) {
			// The pack is drawn with as it was until it is ready anew
			isOptionMissing = false;
			problem = null;
			cancel();
			begin();
		} else if (wantsSpare()) {
			begin();
			isSpare = upcoming != null;
		}
		if (upcoming != null) {
			advance();
		}
	}

	/** Lets go of the old pack and begins with the chosen one. */
	private static void replace() {
		isOutdated = false;
		problem = null;
		boolean hadPipeline = pipeline != null;
		close();
		if (!selected().isEmpty()) {
			begin();
		} else if (hadPipeline) {
			rebuildTerrain();
		}
	}

	/** Whether the pack still runs and still fits to where the player is. */
	private static void checkPipeline() {
		var level = Minecraft.getInstance().level;
		if (problem != null) {
			close();
			rebuildTerrain();
		} else if (drawnDimension != level.dimension()) {
			drawnDimension = level.dimension();
			if (!pack.folder(currentDimension()).equals(pipeline.dimension.folder)) {
				close();
				begin();
			}
		} else if (pipeline.packIds.refresh()) {
			if (pipeline.voxels != null) {
				pipeline.voxels.forget();
			}
			pipeline.distant.nameBlocks();
			// The numbers are in the meshes
			rebuildTerrain();
		}
	}

	private static void rebuildTerrain() {
		Minecraft.getInstance().levelRenderer.allChanged();
	}

	/**
	 * Minecraft only asks for OpenGL 3.2, so the version says nothing about what the driver can do. Calling something that is missing ends
	 * the game.
	 */
	static boolean canDraw() {
		var can = GL.getCapabilities();
		return can.GL_ARB_shader_storage_buffer_object && LongStream
				.of(can.glCreateTextures, can.glNamedBufferStorage, can.glClearNamedBufferData, can.glClearTexImage, can.glCopyImageSubData,
						can.glBindImageTexture, can.glDispatchCompute, can.glProgramUniform1i, can.glBindSampler, can.glTextureStorage2D,
						can.glProgramParameteri, can.glTextureBarrier, can.glBlendFuncSeparateiARB)
				.noneMatch(function -> function == 0);
	}

	private static String currentDimension() {
		return Minecraft.getInstance().level.dimension().location().toString();
	}

	/** The one that was made ready before may be just the right one. */
	private static void begin() {
		if (!canDraw()) {
			fail(new IOException("Shader packs need the abilities of OpenGL 4.5, this graphics card has " + glGetString(GL_VERSION)));
			return;
		}
		if (upcoming != null && !upcoming.isFor(selected(), currentDimension())) {
			cancel();
		}
		if (upcoming == null) {
			upcoming = new PendingPack(selected(), currentDimension(), watched);
		}
	}

	/** Forgets the upcoming pack. */
	private static void cancel() {
		isUpcomingBroken = false;
		isSpare = false;
		if (upcoming != null) {
			upcoming.cancel();
			upcoming = null;
		}
	}

	/** Goes on with the upcoming pack, and draws with it from now on if it is ready. */
	private static void advance() {
		boolean wasOn = pipeline != null;
		try {
			if (!upcoming.advance(System.nanoTime() + (pipeline == null ? STEP_NANOS : STEP_ASIDE_NANOS))) {
				return;
			}
			if (isSpare) {
				if (upcoming.pack().live().names().isEmpty()) {
					// Nothing here can follow, so there is no use for it
					drawnLive = upcoming.live;
					cancel();
				}
				return;
			}
			if (!upcoming.fits()) {
				isOptionMissing = true;
				cancel();
				return;
			}
			if (pipeline != null) {
				upcoming.continueFrom(pipeline);
			}
			// The graphics card may not have room for both
			close();
			var next = upcoming.create();
			pack = upcoming.pack();
			drawnLive = upcoming.live;
			pipeline = next;
			upcoming = null;
			drawnDimension = Minecraft.getInstance().level.dimension();
			pack.warnings().forEach(warning -> LOG.info("{}: {}", selected, warning));
			if (!Preview.isDrawing()) {
				PackConfig.keep(selected(), PackConfig.DIMENSION, drawnDimension.location().toString());
			}
		} catch (IOException | RuntimeException broken) {
			if (isSpare) {
				// The sliders are slower without it, but the pack itself runs
				LOG.info("{} has no version for its sliders: {}", selected, broken.getMessage());
				drawnLive = upcoming.live;
				cancel();
				return;
			}
			cancel();
			if (!isGone(broken) && Distance.giveUp(broken)) {
				isOutdated = true;
			} else {
				fail(broken);
			}
		}
		Batches.setPlain(pipeline != null);
		if (pipeline == null || !wasOn || Engine.current() == null) {
			rebuildTerrain();
		}
	}

	private static void close() {
		if (pipeline != null) {
			pipeline.delete();
			pipeline = null;
			Batches.setPlain(false);
		}
		if (pack != null) {
			pack.close();
			pack = null;
		}
	}

	/** Goes on without the pack. What it already bound is cleaned up before the next picture. */
	static void fail(Exception broken) {
		// The message would be the whole path, and that has the name of the player in it
		var message = isGone(broken) ? "There is no such file" : broken.getMessage();
		problem = message == null ? broken.toString() : message;
		LOG.error("The shader pack {} does not work, going on without it", selected, broken);
		var game = Minecraft.getInstance();
		game.getMainRenderTarget().bindWrite(true);
		String first = problem.lines().limit(PROBLEM_LINES).reduce((one, two) -> one + "\n" + two).orElse("");
		var note = Component.literal("Damascium: " + selected + "\n" + first).withStyle(ChatFormatting.RED);
		// Not now: letters that nobody has seen yet go to the graphics card first, which takes nothing in the middle of a picture
		game.tell(() -> game.gui.getChat().addMessage(note));
	}

	private static boolean isGone(Exception broken) {
		return broken instanceof NoSuchFileException;
	}

	private static String system() {
		return switch (Util.getPlatform()) {
			case WINDOWS -> "WINDOWS";
			case LINUX -> "LINUX";
			case OSX -> "MAC";
			default -> "UNKNOWN";
		};
	}

	private static List<String> extensions() {
		var names = new ArrayList<String>();
		int count = glGetInteger(GL_NUM_EXTENSIONS);
		for (int i = 0; i < count; i++) {
			names.add(glGetStringi(GL_EXTENSIONS, i));
		}
		return names;
	}
}
