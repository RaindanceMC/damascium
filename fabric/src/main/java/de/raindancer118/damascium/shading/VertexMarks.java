package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.shaders.RenderStage;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Which entity, block entity or item the vertices of a mesh belong to.
 *
 * <p>Minecraft gathers many things into one mesh, but a pack wants to know what it draws. So whenever that changes, the mesh remembers from
 * which vertex on, and it is drawn in as many parts as there are different things in it. A program that does not ask still gets everything
 * in one piece.
 */
public final class VertexMarks {
	/** @param from the first vertex, or the first index once a mesh is drawn */
	public record Run(int from, int entity, int blockEntity, int item, RenderStage stage) {
		Run at(int from) {
			return new Run(from, entity, blockEntity, item, stage);
		}

		boolean isAlike(Run other) {
			return entity == other.entity && blockEntity == other.blockEntity && item == other.item && stage == other.stage;
		}
	}

	/** A builder that notes what its vertices belong to. */
	public interface Target {
		/** What is written next belongs to what is drawn now. */
		void damascium$mark();
	}

	/** For quads that are drawn as two triangles, corner by corner. */
	private static final int VERTICES_PER_QUAD = 4;
	private static final int INDICES_PER_QUAD = 6;

	/** Grows with every change, a builder compares it for each vertex. */
	public static int stamp;
	// What is drawn right now, 0 and NONE for nothing special
	static int entity;
	static int blockEntity;
	static int item;
	static RenderStage stage = RenderStage.NONE;

	private VertexMarks() {}

	static void entity(int id) {
		if (entity != id) {
			entity = id;
			stamp++;
		}
	}

	static void blockEntity(int id) {
		if (blockEntity != id) {
			blockEntity = id;
			stamp++;
		}
	}

	static void item(int id) {
		if (item != id) {
			item = id;
			stamp++;
		}
	}

	static void stage(RenderStage next) {
		if (stage != next) {
			stage = next;
			stamp++;
		}
	}

	/** When a picture ends in the middle of something. */
	static void forget() {
		entity(0);
		blockEntity(0);
		item(0);
		stage(RenderStage.NONE);
	}

	/** @return what is drawn now, from the given vertex on */
	static Run now(int vertex) {
		return new Run(vertex, entity, blockEntity, item, stage);
	}

	/**
	 * Adds what is drawn now to the runs of a mesh.
	 * @param vertex the first one that belongs to it
	 */
	public static List<Run> add(List<Run> runs, int vertex) {
		return add(runs, now(vertex));
	}

	private static List<Run> add(List<Run> runs, Run run) {
		if (runs == null) {
			runs = new ArrayList<>(2);
		}
		if (!runs.isEmpty() && runs.getLast().from == run.from) {
			runs.removeLast();
		}
		if (runs.isEmpty()) {
			// Vertices before the first run belong to nobody and would not be drawn. Another mod may have written some without a word
			runs.add(run.at(0));
		} else if (!runs.getLast().isAlike(run)) {
			runs.add(run);
		}
		return runs;
	}

	/**
	 * Adds the runs that {@link #cut} returned.
	 * @param vertex the first one that belongs to them
	 */
	public static List<Run> add(List<Run> runs, int vertex, List<Run> more) {
		for (var run : more) {
			runs = add(runs, run.at(vertex + run.from));
		}
		return runs;
	}

	/** @return what the vertices between these belong to, counted from the first */
	public static List<Run> cut(List<Run> runs, int first, int end) {
		int from = runs.size() - 1;
		while (from > 0 && runs.get(from).from > first) {
			from--;
		}
		int to = from + 1;
		while (to < runs.size() && runs.get(to).from < end) {
			to++;
		}
		var cut = new ArrayList<Run>(to - from);
		for (int i = from; i < to; i++) {
			cut.add(runs.get(i).at(Math.max(0, runs.get(i).from - first)));
		}
		return cut;
	}

	/** @return the runs of a mesh as they are drawn, counted in indices */
	public static List<Run> byIndex(List<Run> runs, MeshData mesh) {
		if (runs == null) {
			return List.of();
		}
		var mode = mesh.drawState().mode();
		if (runs.size() == 1 || mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.LINES) {
			return runs;
		}
		var indices = mesh.indexBuffer();
		return indices == null ? byIndex(runs, VERTICES_PER_QUAD, INDICES_PER_QUAD)
				: byIndex(runs, indices, mesh.drawState().indexType() == VertexFormat.IndexType.INT);
	}

	/** The same runs, but counted in the indices of quads that are drawn in their order. */
	static List<Run> byIndex(List<Run> runs, int verticesPerPart, int indicesPerPart) {
		return runs.stream().map(run -> run.at(run.from / verticesPerPart * indicesPerPart)).toList();
	}

	/** The same runs for quads that were sorted: whoever stands behind the indices, one after another. */
	static List<Run> byIndex(List<Run> runs, ByteBuffer indices, boolean areInts) {
		var sorted = new ArrayList<Run>();
		int size = areInts ? Integer.BYTES : Short.BYTES;
		int count = indices.remaining() / size;
		for (int i = 0; i + INDICES_PER_QUAD <= count; i += INDICES_PER_QUAD) {
			int at = indices.position() + i * size;
			int vertex = areInts ? indices.getInt(at) : indices.getShort(at) & 0xFFFF;
			int run = runs.size() - 1;
			while (run > 0 && runs.get(run).from > vertex) {
				run--;
			}
			var found = runs.get(run);
			if (sorted.isEmpty() || !sorted.getLast().isAlike(found)) {
				sorted.add(found.at(i));
			}
		}
		return sorted;
	}
}
