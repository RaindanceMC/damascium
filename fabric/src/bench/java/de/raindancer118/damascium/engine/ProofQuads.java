package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ChunkTrackingView;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL32C;

/** Knows the quads of every section on the graphics card, whether the engine wants to draw them or not, and draws any of them. */
final class ProofQuads {
	private static final int CHUNK = 1 << 16;
	/** Never longer than what the pattern of indices is good for. */
	private static final int SHORT = 256;
	/** By slot. */
	private static final Map<Integer, Section> SECTIONS = new HashMap<>();
	/** How many quads of the translucent layer, by slot. */
	private static final Map<Integer, Integer> WATER = new HashMap<>();
	private static Buffer list;

	private ProofQuads() {}

	static void stored(Section section, Mesh mesh) {
		SECTIONS.put(section.slot, section);
		WATER.put(section.slot, mesh.counts[Mesh.TRANSLUCENT]);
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
	static int[] slots(ComputeRenderer gpu, int[] listed) {
		if (!System.getProperty("duel.proof").equals("all")) {
			return Arrays.stream(listed).mapToObj(gpu.ids::get).filter(Objects::nonNull).mapToInt(section -> section.slot).toArray();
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
			if (section == null) {
				continue;
			}
			boolean water = layer == Layer.TRANSLUCENT;
			int first = section.base + (water ? section.opaque : Arrays.stream(section.layers, 0, layer).sum());
			IntStream.range(first, first + (water ? WATER.get(slot) : section.layers[layer])).forEach(quads);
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
	private static void drawInPlace(int[] quads) {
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
	 * With the programs of a shader pack.
	 *
	 * @param areListed whether the program looks up its quads in the list
	 * @return in how many pixels one of these quads is in front of what is there
	 */
	static int countNearer(ComputeRenderer gpu, int layer, int[] quads, boolean areListed, Viewpoint viewpoint) {
		int nearer = 0;
		var pack = gpu.pack;
		var program = pack.begin(layer, PackPainter.Step.BOTH, viewpoint);
		if (program != null && quads.length > 0) {
			gpu.bindForPack(program);
			if (areListed) {
				program.set("damascium_Changed", 0);
				bindList(quads, TerrainPasses.FIRST_STORAGE + 3);
			}
			RenderSystem.colorMask(false, false, false, false);
			RenderSystem.depthMask(false);
			RenderSystem.depthFunc(GL11C.GL_LESS);
			nearer = countPixels(() -> {
				if (areListed) {
					drawListed(quads.length);
				} else {
					drawInPlace(quads);
				}
			});
			RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		}
		pack.end(layer);
		return nearer;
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
