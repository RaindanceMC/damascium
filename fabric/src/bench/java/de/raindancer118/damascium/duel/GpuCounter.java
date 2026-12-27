package de.raindancer118.damascium.duel;

import java.util.LinkedHashMap;
import java.util.Map;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** Counts what the GPU has to chew through per frame and pass. Reading it back stalls, so never while timing. */
final class GpuCounter {
	static final boolean WANTED = Boolean.getBoolean("duel.count");
	/** Triangles, those left after clipping and back faces, vertices, pixels. From GL_ARB_pipeline_statistics_query. */
	private static final int[] KINDS = {0x82EF, 0x82F7, 0x82F0, 0x82F4};
	private static final Map<String, long[]> FRAME = new LinkedHashMap<>();
	private static Map<String, long[]> last = Map.of();
	private static int[] queries;
	private static boolean open;

	private GpuCounter() {}

	static void beginFrame() {
		if (WANTED) {
			FRAME.clear();
			begin();
		}
	}

	private static void begin() {
		if (queries == null) {
			queries = new int[KINDS.length];
			GL15C.glGenQueries(queries);
		}
		for (int i = 0; i < KINDS.length; i++) {
			GL15C.glBeginQuery(KINDS[i], queries[i]);
		}
		open = true;
	}

	/** Everything since the last cut belongs to the label. */
	static void cut(String label) {
		if (open) {
			var counts = FRAME.computeIfAbsent(label, k -> new long[KINDS.length]);
			for (int i = 0; i < KINDS.length; i++) {
				GL15C.glEndQuery(KINDS[i]);
				counts[i] += GL33C.glGetQueryObjectui64(queries[i], GL15C.GL_QUERY_RESULT);
			}
			begin();
		}
	}

	static void endFrame() {
		if (open) {
			open = false;
			for (int kind : KINDS) {
				GL15C.glEndQuery(kind);
			}
			last = new LinkedHashMap<>(FRAME);
		}
	}

	static void report(String key) {
		var total = new long[KINDS.length];
		last.forEach((label, counts) -> {
			print(key, label, counts);
			for (int i = 0; i < total.length; i++) {
				total[i] += counts[i];
			}
		});
		print(key, "all", total);
	}

	private static void print(String key, String label, long[] counts) {
		if (counts[0] > 0) {
			System.out
					.println("DUEL %-12s %-24s triangles %,10d  drawn %,10d  vertices %,10d  pixels %,11d".formatted(key, label, counts[0],
							counts[1], counts[2], counts[3]));
		}
	}
}
