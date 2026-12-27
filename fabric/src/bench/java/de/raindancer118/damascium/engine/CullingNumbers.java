package de.raindancer118.damascium.engine;

import java.util.stream.IntStream;
import org.lwjgl.opengl.GL45C;

/** What the culling had to do and what came of it, once in a while: {@code -Dduel.numbers=true}. */
public final class CullingNumbers {
	public static final boolean ARE_WANTED = Boolean.getBoolean("duel.numbers");
	private static final int EVERY = 500;
	private static int frames;

	private CullingNumbers() {}

	/** @param renderer its type is not public */
	public static void frame(Object renderer) {
		if (++frames % EVERY != 0) {
			return;
		}
		var terrain = (ComputeRenderer) renderer;
		int[] head = head(terrain.visible.last);
		System.out.println(
				"NUMBERS sections %d, blocks %,d, drawn before %,d, new %,d".formatted(terrain.opaque.length, head[3], total(head, 0),
						total(head, Layer.OPAQUE)));
	}

	private static int[] head(VisibleQuads.Found found) {
		int[] head = new int[7 * QuadLists.COUNTER_BYTES / 4];
		GL45C.glGetNamedBufferSubData(found.frame.id(), 0, head);
		return head;
	}

	/** @return how many were drawn, those from the picture before and the new ones */
	static int quads(VisibleQuads.Found found) {
		int[] head = head(found);
		return total(head, 0) + total(head, Layer.OPAQUE);
	}

	private static int total(int[] head, int from) {
		return IntStream.range(from, from + Layer.OPAQUE).map(kind -> head[(kind + 1) * QuadLists.COUNTER_BYTES / 4]).sum();
	}
}
