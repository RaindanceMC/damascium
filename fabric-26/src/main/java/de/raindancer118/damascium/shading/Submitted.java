package de.raindancer118.damascium.shading;

import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.function.Consumer;
import org.lwjgl.system.MemoryUtil;

/** What belongs to whom between the moment when Minecraft notes something down and the one when it is drawn. */
public final class Submitted {
	private static final int VERTICES_PER_QUAD = 4;
	private static final int INDICES_PER_QUAD = 6;

	private Submitted() {}

	/** @return who is being noted down, null without a pack */
	public static VertexMarks.Run now() {
		return Frame.isDrawing() ? VertexMarks.now(0) : null;
	}

	/** What is written from now on belongs to this one. */
	public static void goOn(VertexMarks.Run owner) {
		if (owner != null && Frame.isDrawing()) {
			VertexMarks.entity(owner.entity());
			VertexMarks.blockEntity(owner.blockEntity());
			VertexMarks.item(owner.item());
			VertexMarks.stage(owner.stage());
		}
	}

	/** @return the runs of vertices that are drawn in their order, counted in the indices that they get */
	public static List<VertexMarks.Run> byIndex(List<VertexMarks.Run> runs, PrimitiveTopology topology) {
		return runs.size() > 1 && (topology == PrimitiveTopology.QUADS || topology == PrimitiveTopology.LINES)
				? VertexMarks.byIndex(runs, VERTICES_PER_QUAD, INDICES_PER_QUAD)
				: runs;
	}

	/**
	 * Sorts quads and finds out where in the order everything ends up.
	 *
	 * @param runs counted like {@link #byIndex} says
	 * @param count how many indices there will be. Not taken from the centroids: NoRisk leaves those out for whatever is opaque
	 * @param to where the indices go. It belongs to the graphics card, reading there takes forever
	 * @param sort writes the indices
	 * @return the same runs, counted in the sorted indices
	 */
	public static List<VertexMarks.Run> sort(List<VertexMarks.Run> runs, int count, IndexType type, ByteBuffer to,
			Consumer<ByteBuffer> sort) {
		if (runs.size() < 2) {
			sort.accept(to);
			return runs;
		}
		boolean areInts = type == IndexType.INT;
		var here = MemoryUtil.memAlloc(count * (areInts ? Integer.BYTES : Short.BYTES));
		try {
			sort.accept(here);
			to.put(here.clear());
			here.clear();
			return VertexMarks.byIndex(runs, here, areInts);
		} finally {
			MemoryUtil.memFree(here);
		}
	}
}
