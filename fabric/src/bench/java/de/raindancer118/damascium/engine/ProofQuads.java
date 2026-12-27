package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ChunkTrackingView;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;

/** Knows the quads of every section on the graphics card, whether the engine wants to draw them or not, and draws any of them. */
final class ProofQuads {
	private static final int CHUNK = 1 << 16;
	/** Never longer than what the pattern of indices is good for. */
	private static final int SHORT = 256;
	private static final int MOST_FOUND = 3;
	/** In front of the corners, as in {@link CornerFeedback}. */
	/** By slot. */
	private static final Map<Integer, Section> SECTIONS = new HashMap<>();
	/** How many quads in each layer up to the translucent one, by slot. */
	private static final Map<Integer, int[]> LAYERS = new HashMap<>();
	/** The frame in which it was stored, by slot. */
	private static final Map<Integer, Integer> STORED = new HashMap<>();
	private static int frame;
	private static Buffer list;

	private ProofQuads() {}

	static void stored(Section section, Mesh mesh) {
		SECTIONS.put(section.slot, section);
		int[] layers = new int[Layer.TRANSLUCENT + 1];
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			layers[group / Quads.SIDES] += mesh.counts[group];
		}
		layers[Layer.TRANSLUCENT] = mesh.counts[Mesh.TRANSLUCENT];
		LAYERS.put(section.slot, layers);
		STORED.put(section.slot, frame);
	}

	static void nextFrame() {
		frame++;
	}

	/** @return how many frames ago the section with this quad was stored, 0 for the one that is being drawn */
	static int age(int quad) {
		return SECTIONS.values().stream().filter(section -> quad >= section.base && quad < section.base + section.total)
				.mapToInt(section -> frame - STORED.get(section.slot)).min().orElse(-1);
	}

	/** Those of an engine before this one do not count. */
	static void forgetOthersThan(ComputeRenderer gpu) {
		SECTIONS.values().removeIf(section -> section.id >= gpu.ids.limit() || section.id < 0 || gpu.ids.get(section.id) != section);
	}

	static Section section(int slot) {
		return SECTIONS.get(slot);
	}

	static Collection<Section> sections() {
		return SECTIONS.values();
	}

	/**
	 * @param listed what the engine found in reach
	 * @return the slots of these, or of really all in the render distance with {@code -Dduel.proof=all}
	 */
	static int[] slots(TerrainRenderer terrain, int[] listed) {
		if (!System.getProperty("duel.proof").equals("all")) {
			return Arrays.stream(listed).mapToObj(terrain.ids::get).filter(Objects::nonNull).mapToInt(section -> section.slot).toArray();
		}
		int distance = Minecraft.getInstance().options.getEffectiveRenderDistance();
		var reach = Engine.current().reach;
		return SECTIONS.values().stream()
				.filter(section -> section.total > 0
						&& ChunkTrackingView.isInViewDistance(reach.x(), reach.z(), distance, section.x, section.z))
				.mapToInt(section -> section.slot).toArray();
	}

	/** @return the quads of one layer in these sections, one section after the other */
	static int[] of(int[] slots, int layer) {
		var quads = IntStream.builder();
		for (int slot : slots) {
			var section = SECTIONS.get(slot);
			if (section == null || section.id < 0) {
				continue;
			}
			int[] layers = LAYERS.get(slot);
			int first = section.base + Arrays.stream(layers, 0, layer).sum();
			IntStream.range(first, first + layers[layer]).forEach(quads);
		}
		return quads.build().toArray();
	}

	/** Makes these the quads that a shader finds in the list at this binding. */
	static void bindList(int[] quads, int binding) {
		if (list == null) {
			list = new Buffer(1 << 20);
		}
		list.ensure(4L * quads.length, false);
		list.write(quads);
		list.bindStorage(binding);
	}

	/** Draws so many quads of the list. */
	static void drawListed(int count) {
		for (int first = 0; first < count; first += CHUNK) {
			GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * Math.min(CHUNK, count - first), GL11C.GL_UNSIGNED_INT, 0, 4 * first);
		}
	}

	/** Draws them from where they are, for programs that read no list. */
	static void drawInPlace(int[] quads) {
		for (int first = 0; first < quads.length;) {
			int count = 1;
			while (first + count < quads.length && quads[first + count] == quads[first] + count && count < SHORT) {
				count++;
			}
			GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, 6 * count, GL11C.GL_UNSIGNED_INT, 0, 4 * quads[first]);
			first += count;
		}
	}

	/**
	 * What of a complete picture is not in the real one.
	 *
	 * @param counted in how many pixels it is nearer, as the graphics card counts them
	 * @param missing in how many that changes the depth. Intel's cards count a few in the lowest row that are exactly as deep
	 * @param which the first few quads there
	 */
	record Nearer(int counted, int missing, List<String> which) {
		private static final Nearer NOTHING = new Nearer(0, 0, List.of());
	}

	/**
	 * With the programs of a shader pack.
	 *
	 * @param areListed whether the program looks up its quads in the list
	 * @return in how many pixels one of these quads is in front of what is there
	 */
	static int countNearer(ComputeRenderer gpu, int layer, int[] quads, boolean areListed, Viewpoint viewpoint) {
		return withPack(gpu, layer, areListed, viewpoint, program -> countPixels(quads, areListed)).orElse(0);
	}

	/** Likewise, but looks at the depth as well, and leaves the complete one behind. */
	static Nearer findNearer(ComputeRenderer gpu, int layer, int[] quads, boolean areListed, Viewpoint viewpoint) {
		return withPack(gpu, layer, areListed, viewpoint, program -> {
			int counted = countPixels(quads, areListed);
			if (counted == 0) {
				return Nearer.NOTHING;
			}
			int[] first = narrow(quads, areListed).limit(MOST_FOUND).toArray();
			float[] before = depth(gpu.pack.passes);
			RenderSystem.depthMask(true);
			countPixels(quads, areListed);
			RenderSystem.depthMask(false);
			float[] after = depth(gpu.pack.passes);
			int missing = (int) IntStream.range(0, before.length).filter(i -> after[i] < before[i]).count();
			return new Nearer(counted, missing, Arrays.stream(first)
					.mapToObj(quad -> QuadFinder.describe(gpu, quad, layer) + (areListed ? moved(program, quad, layer) : "")).toList());
		}).orElse(Nearer.NOTHING);
	}

	/** @return what the count says while the pack draws only what is nearer than the picture, and changes nothing */
	private static <T> Optional<T> withPack(ComputeRenderer gpu, int layer, boolean areListed, Viewpoint viewpoint,
			Function<Program, T> count) {
		var program = gpu.pack.begin(layer, PackPainter.Step.BOTH, viewpoint);
		Optional<T> result = Optional.empty();
		if (program != null) {
			gpu.bindForPack(program);
			if (areListed) {
				program.set("damascium_Changed", 0);
			}
			RenderSystem.colorMask(false, false, false, false);
			RenderSystem.depthMask(false);
			RenderSystem.depthFunc(GL11C.GL_LESS);
			result = Optional.of(count.apply(program));
			RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		}
		gpu.pack.end(layer);
		return result;
	}

	private static float[] depth(TerrainPasses passes) {
		var depth = new float[passes.width() * passes.height()];
		GL11C.glReadPixels(0, 0, passes.width(), passes.height(), GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, depth);
		return depth;
	}

	/** @return those that are in front, found by halving the range for as long as there is one in it */
	static IntStream narrow(int[] quads, boolean areListed) {
		if (countPixels(quads, areListed) == 0) {
			return IntStream.empty();
		}
		if (quads.length == 1) {
			return IntStream.of(quads);
		}
		var halves = Stream.of(Arrays.copyOfRange(quads, 0, quads.length / 2), Arrays.copyOfRange(quads, quads.length / 2, quads.length));
		return halves.flatMapToInt(half -> narrow(half, areListed));
	}

	/** Has the pack tell where it puts the corners of a quad, all zeros if they are behind the camera. */
	private static String moved(Program program, int quad, int layer) {
		var reports = new Buffer(CornerFeedback.BYTES);
		reports.clear();
		int turn = quad / FaceTilt.PLACES % FaceTilt.KINDS;
		int place = layer * FaceTilt.PLACES + quad % FaceTilt.PLACES;
		// As feedback.glsl gives out tickets
		GL45C.glNamedBufferSubData(reports.id(), CornerFeedback.HEAD_BYTES + FaceTilt.BYTES + (long) place * Integer.BYTES,
				new int[] {(quad + 1) * (2 * turn + 0x9E3779B1)});
		reports.bindStorage(PackPainter.FEEDBACK_BINDING);
		program.set("damascium_Turn", turn, 0);
		countPixels(new int[] {quad}, true);
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		var corners = new float[FaceTilt.QUAD_BYTES / Float.BYTES];
		GL45C.glGetNamedBufferSubData(reports.id(), CornerFeedback.HEAD_BYTES + (long) place * FaceTilt.QUAD_BYTES, corners);
		reports.delete();
		var text = new StringBuilder("\n      moved from the camera to");
		for (int corner = 0; corner < corners.length; corner += FaceTilt.CORNER_BYTES / Float.BYTES) {
			text.append(String.format(" %.3f/%.3f/%.3f to %.3f/%.3f/%.3f", corners[corner], corners[corner + 1], corners[corner + 2],
					corners[corner + 4], corners[corner + 5], corners[corner + 6]));
		}
		return text.toString();
	}

	private static int countPixels(int[] quads, boolean areListed) {
		if (quads.length == 0) {
			return 0;
		}
		if (areListed) {
			bindList(quads, TerrainPasses.FIRST_STORAGE + 3);
			return countPixels(() -> drawListed(quads.length));
		}
		return countPixels(() -> drawInPlace(quads));
	}

	/** @return how many pixels pass the depth test */
	static int countPixels(Runnable draw) {
		int query = GL15C.glGenQueries();
		GL15C.glBeginQuery(GL15C.GL_SAMPLES_PASSED, query);
		draw.run();
		GL15C.glEndQuery(GL15C.GL_SAMPLES_PASSED);
		int pixels = GL15C.glGetQueryObjecti(query, GL15C.GL_QUERY_RESULT);
		GL15C.glDeleteQueries(query);
		return pixels;
	}
}
