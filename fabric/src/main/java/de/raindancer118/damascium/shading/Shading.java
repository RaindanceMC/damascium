package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL30C.*;

import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.StandardMacros;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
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

/**
 * The shader pack that is drawn with, if any.
 *
 * <p>Its name stands in config/damascium-shaders.properties. Who comes from Iris and has no such file yet keeps the pack chosen there.
 * The options of a pack are in a .txt next to it, just like in Iris and OptiFine.
 */
public final class Shading {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final String KEY = "shaderPack";
	private static final String LAST = "lastShaderPack";
	/** The dimension that the chosen pack was last seen in, the next start makes it ready for this one */
	private static final String PLACE = "lastDimension";
	/** Packs that are prepared as well, with a character between them that no file name can have */
	private static final String WISHED = "prepare";
	/** The version that packs take us for */
	private static final String IRIS = "1.8.8";

	private static TerrainPasses.Inputs terrainInputs;
	/** Null until somebody asks */
	private static String selected;
	private static ShaderPack pack;
	private static Pipeline pipeline;
	private static String problem;
	private static boolean isOutdated = true;
	/** Whether Distant Horizons draws, packs are compiled for one of both */
	private static boolean isDistant;
	/** Between two of these the loading screen moves on. */
	private static final long STEP = 25_000_000;

	/** The pack whose options were changed since they were last read, null if there is none */
	private static String changed;
	private static PendingPack upcoming;
	/** The upcoming pack is broken. */
	private static boolean hasNoHope;
	/** The dimension of the last picture */
	private static ResourceKey<Level> place;

	private Shading() {}

	// What a screen needs

	/** Zips and folders in the folder shaderpacks */
	public static List<String> packs() {
		if (!Files.isDirectory(folder())) {
			return List.of();
		}
		try (var files = Files.list(folder())) {
			return files.filter(file -> file.toString().endsWith(".zip") || Files.isDirectory(file.resolve("shaders")))
					.map(file -> file.getFileName().toString())
					.sorted(String.CASE_INSENSITIVE_ORDER).toList();
		} catch (IOException broken) {
			LOG.warn("Cannot look into {}", folder(), broken);
			return List.of();
		}
	}

	public static Path folder() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderpacks");
	}

	/** The name of the pack, an empty text without one */
	public static String selected() {
		if (selected == null) {
			String wish = System.getProperty("damascium." + KEY);
			selected = wish == null ? stored() : wish;
		}
		return selected;
	}

	/** @param name one of {@link #packs}, an empty text for none. Counts from the next picture on. */
	public static void select(String name) {
		var last = !name.isEmpty() ? name : selected().isEmpty() ? last() : selected();
		selected = name;
		keep(Map.of(LAST, last));
		if (!name.isEmpty()) {
			Preparation.add(name);
		}
		reload();
	}

	/** The pack that was drawn with before there was none, an empty text if it is gone */
	public static String last() {
		var last = read(config()).getOrDefault(LAST, "");
		return packs().contains(last) ? last : "";
	}

	/** Reads a pack on any thread. The caller closes it. */
	interface Opening {
		ShaderPack open() throws IOException;
	}

	/** Opens a pack to show its menu, options and profiles. The caller closes it. */
	public static ShaderPack open(String name) throws IOException {
		return opening(name).open();
	}

	/** Asks the graphics card and the game for everything that the pack wants to know. */
	static Opening opening(String name) {
		var macros = StandardMacros.of(SharedConstants.getCurrentVersion().getName(), IRIS, system(), glGetString(GL_VERSION),
				glGetString(GL_SHADING_LANGUAGE_VERSION), glGetString(GL_VENDOR), glGetString(GL_RENDERER), extensions());
		WorldUniforms.biomeMacros().forEach(macros::define);
		macros.define("MC_MIPMAP_LEVEL", String.valueOf(Minecraft.getInstance().options.mipmapLevels().get()));
		if (Distance.isDrawn()) {
			macros.define("DISTANT_HORIZONS", "");
		}
		// Neither the terrain nor the rest hands out patches
		var usable = EnumSet.complementOf(EnumSet.of(Feature.TESSELLATION_SHADERS));
		return () -> ShaderPack.open(folder().resolve(name), ShaderPack.settings(options(name)), macros, usable);
	}

	/** Changes options of a pack and keeps the others. They count from {@link #apply} on. */
	public static void change(String name, Map<String, String> changes) throws IOException {
		var options = new TreeMap<>(ShaderPack.settings(options(name)));
		options.putAll(changes);
		write(options(name), options);
		changed = name;
	}

	/** Nobody wants to wait after each of many changes. */
	public static void apply() {
		if (changed == null) {
			return;
		}
		if (changed.equals(selected()) || wished().contains(changed)) {
			Preparation.add(changed);
		}
		if (changed.equals(selected())) {
			reload();
		}
		changed = null;
	}

	/** Names of the packs that the player wants to have prepared besides the chosen one */
	static Set<String> wished() {
		var names = read(config()).getOrDefault(WISHED, "");
		return names.isEmpty() ? Set.of() : new LinkedHashSet<>(List.of(names.split("/")));
	}

	static void wish(String name, boolean on) {
		var names = new LinkedHashSet<>(wished());
		if (on ? names.add(name) : names.remove(name)) {
			keep(Map.of(WISHED, String.join("/", names)));
			if (on) {
				Preparation.add(name);
			} else {
				Preparation.remove(name);
			}
		}
	}

	/**
	 * Between two worlds: gets the chosen pack ready for the next one, so that nobody has to wait for it there.
	 * @param until when to stop
	 */
	public static void getReady(long until) {
		if (isOutdated && pipeline != null) {
			close();
		}
		if (selected().isEmpty() || pipeline != null || hasNoHope || !canDraw()) {
			return;
		}
		if (upcoming == null) {
			upcoming = new PendingPack(selected(), lastPlace());
		}
		try {
			upcoming.advance(until);
		} catch (IOException | RuntimeException broken) {
			// The next world tells what is wrong with it
			hasNoHope = true;
		}
	}

	static String lastPlace() {
		return read(config()).getOrDefault(PLACE, "minecraft:overworld");
	}

	/** Reads everything again before the next picture, also after an error. */
	public static void reload() {
		Distance.isGivenUp = false;
		isOutdated = true;
		cancel();
	}

	/** Why the chosen pack does not run, null if it does */
	public static String problem() {
		return problem;
	}

	/** The game loads its shaders or letters anew. */
	public static void forget() {
		Preparation.forget();
		if (upcoming != null) {
			// It may just be looking at them
			cancel();
			isOutdated = true;
		}
		if (pipeline != null) {
			pipeline.draws.forget();
		}
	}

	public static boolean isOn() {
		return pipeline != null;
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

	/** Whether {@link #update} has something to do because another pack was chosen, or none */
	public static boolean isBehind() {
		return upcoming != null || isOutdated && (pipeline != null || !selected().isEmpty());
	}

	/** Whether the chosen pack is not there yet, so there is nothing to show of the world */
	public static boolean isLoading() {
		return upcoming != null && Minecraft.getInstance().level != null;
	}

	/** @return how many of its programs are there */
	public static int done() {
		return upcoming.done();
	}

	/** @return how many programs it needs, 0 while that is not known yet */
	public static int total() {
		return upcoming.total();
	}

	/** Before each picture of the world, while nothing is being drawn */
	public static void update() {
		if (!isOutdated && pack == null && problem == null && upcoming == null) {
			return;
		}
		var game = Minecraft.getInstance();
		if (!selected().isEmpty() && isDistant != Distance.isDrawn()) {
			isDistant = !isDistant;
			isOutdated = true;
		}
		if (isOutdated) {
			isOutdated = false;
			problem = null;
			boolean had = pipeline != null;
			close();
			if (!selected().isEmpty()) {
				begin();
			} else if (had) {
				game.levelRenderer.allChanged();
			}
		} else if (problem != null && pipeline != null) {
			close();
			game.levelRenderer.allChanged();
		} else if (pipeline != null && place != game.level.dimension()) {
			place = game.level.dimension();
			if (!pack.folder(dimension()).equals(pipeline.dimension.folder)) {
				close();
				begin();
			}
		} else if (pipeline != null && pipeline.names.refresh()) {
			// The numbers are in the meshes
			game.levelRenderer.allChanged();
		}
		if (upcoming != null) {
			advance();
		}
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

	private static String dimension() {
		return Minecraft.getInstance().level.dimension().location().toString();
	}

	/** The one that was made ready before may be just the right one. */
	private static void begin() {
		if (!canDraw()) {
			fail(new IOException("Shader packs need the abilities of OpenGL 4.5, this graphics card has " + glGetString(GL_VERSION)));
			return;
		}
		if (upcoming != null && !upcoming.isFor(selected(), dimension())) {
			cancel();
		}
		if (upcoming == null) {
			upcoming = new PendingPack(selected(), dimension());
		}
	}

	private static void cancel() {
		hasNoHope = false;
		if (upcoming != null) {
			upcoming.cancel();
			upcoming = null;
		}
	}

	private static void advance() {
		var game = Minecraft.getInstance();
		try {
			if (!upcoming.advance(System.nanoTime() + STEP)) {
				return;
			}
			var next = upcoming.create();
			pack = upcoming.pack();
			pipeline = next;
			upcoming = null;
			place = game.level.dimension();
			pack.warnings().forEach(warning -> LOG.info("{}: {}", selected, warning));
			if (!Preview.isDrawing()) {
				keep(Map.of(PLACE, place.location().toString()));
			}
		} catch (IOException | RuntimeException broken) {
			cancel();
			if (!Distance.giveUp(broken)) {
				fail(broken);
			}
		}
		Batches.setPlain(pipeline != null);
		game.levelRenderer.allChanged();
	}

	private static void stop() {
		if (pipeline != null) {
			pipeline.delete();
			pipeline = null;
			Batches.setPlain(false);
		}
	}

	private static void close() {
		stop();
		if (pack != null) {
			pack.close();
			pack = null;
		}
	}

	/** Goes on without the pack. What it already bound is cleaned up before the next picture. */
	static void fail(Exception broken) {
		problem = broken.getMessage() == null ? broken.toString() : broken.getMessage();
		LOG.error("The shader pack {} does not work, going on without it", selected, broken);
		var game = Minecraft.getInstance();
		game.getMainRenderTarget().bindWrite(true);
		String first = problem.lines().limit(4).reduce((one, two) -> one + "\n" + two).orElse("");
		game.gui.getChat().addMessage(Component.literal("Damascium: " + selected + "\n" + first).withStyle(ChatFormatting.RED));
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

	// Files

	private static Path config() {
		return Platform.configFolder().resolve("damascium-shaders.properties");
	}

	/** Where finished programs are kept */
	static Path cache() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve(".cache/damascium-shaders");
	}

	/** Changes some of our notes. The chosen pack is always one of them, without it we would ask Iris. */
	private static void keep(Map<String, String> changes) {
		var notes = new TreeMap<>(read(config()));
		notes.put(KEY, selected());
		notes.putAll(changes);
		write(config(), notes);
	}

	private static Path options(String name) {
		return folder().resolve(name + ".txt");
	}

	private static String stored() {
		if (Files.exists(config())) {
			return read(config()).getOrDefault(KEY, "");
		}
		var iris = read(Platform.configFolder().resolve("iris.properties"));
		return "true".equals(iris.get("enableShaders")) ? iris.getOrDefault(KEY, "") : "";
	}

	private static Map<String, String> read(Path file) {
		var values = new HashMap<String, String>();
		if (Files.exists(file)) {
			var stored = new Properties();
			try (var reader = Files.newBufferedReader(file)) {
				stored.load(reader);
			} catch (IOException | IllegalArgumentException broken) {
				LOG.warn("Cannot read {}", file, broken);
			}
			stored.stringPropertyNames().forEach(name -> values.put(name, stored.getProperty(name).trim()));
		}
		return values;
	}

	private static void write(Path file, Map<String, String> values) {
		var text = new StringBuilder();
		values.forEach((name, value) -> text.append(name).append('=').append(value).append('\n'));
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException broken) {
			LOG.warn("Cannot write {}", file, broken);
		}
	}
}
