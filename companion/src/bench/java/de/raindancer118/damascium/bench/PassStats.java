package de.raindancer118.damascium.bench;

import java.util.LinkedHashMap;
import java.util.Map;
import org.lwjgl.opengl.ARBPipelineStatisticsQuery;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/** Counts vertices, triangles and pixels of the DH passes, sampled once per second because the queries themselves cost time. */
public final class PassStats {
	private static final int[] TARGETS = {
		ARBPipelineStatisticsQuery.GL_VERTICES_SUBMITTED_ARB,
		ARBPipelineStatisticsQuery.GL_VERTEX_SHADER_INVOCATIONS_ARB,
		ARBPipelineStatisticsQuery.GL_CLIPPING_OUTPUT_PRIMITIVES_ARB,
		ARBPipelineStatisticsQuery.GL_FRAGMENT_SHADER_INVOCATIONS_ARB,
		GL15.GL_SAMPLES_PASSED,
	};
	private static final String[] NAMES = {"vertices", "vs runs", "triangles on screen", "fs runs", "pixels written"};
	private static final Map<String, int[]> OPEN = new LinkedHashMap<>();
	private static final Map<String, Long> LAST = new LinkedHashMap<>();
	private static String active;

	private PassStats() {
	}

	public static void begin(String label) {
		if (active != null || System.nanoTime() - LAST.getOrDefault(label, 0L) < 1_000_000_000L) {
			return;
		}
		active = label;
		LAST.put(label, System.nanoTime());
		var queries = new int[TARGETS.length];
		GL15.glGenQueries(queries);
		for (int i = 0; i < TARGETS.length; i++) {
			GL15.glBeginQuery(TARGETS[i], queries[i]);
		}
		OPEN.put(label, queries);
	}

	public static void end(String label) {
		if (!label.equals(active)) {
			return;
		}
		active = null;
		for (int target : TARGETS) {
			GL15.glEndQuery(target);
		}
	}

	public static String collect() {
		var text = new StringBuilder();
		OPEN.forEach((label, queries) -> {
			text.append("  stats ").append(label).append(':');
			for (int i = 0; i < queries.length; i++) {
				text.append(String.format(" %s %,d;", NAMES[i], GL33.glGetQueryObjecti64(queries[i], GL15.GL_QUERY_RESULT)));
			}
			text.append('\n');
			GL15.glDeleteQueries(queries);
		});
		OPEN.clear();
		return text.toString();
	}
}
