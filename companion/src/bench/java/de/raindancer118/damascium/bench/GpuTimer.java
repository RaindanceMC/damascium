package de.raindancer118.damascium.bench;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.opengl.GL33C;

/** Timestamps every named render pass and reads them back a few frames later, so measuring never stalls the GPU. */
public final class GpuTimer {
	private static final int LATENCY = 6;

	private record Span(String label, int begin, int end) {}

	private static final class Frame {
		final List<Span> spans = new ArrayList<>();
		int begin;
		int end;
		boolean pending;
	}

	private static final Frame[] FRAMES = new Frame[LATENCY];
	private static final List<Integer> FREE = new ArrayList<>();
	private static final Map<String, long[]> TOTALS = new LinkedHashMap<>();
	private static final List<Long> FRAME_NS = new ArrayList<>();
	private static int index;
	private static int skip;
	private static boolean active;
	private static final ArrayDeque<String> STACK = new ArrayDeque<>();
	private static int openQuery;

	static {
		for (int i = 0; i < LATENCY; i++) {
			FRAMES[i] = new Frame();
		}
	}

	private GpuTimer() {}

	private static int stamp() {
		int query = FREE.isEmpty() ? GL33C.glGenQueries() : FREE.remove(FREE.size() - 1);
		GL33C.glQueryCounter(query, GL33C.GL_TIMESTAMP);
		return query;
	}

	private static long take(int query) {
		long value = GL33C.glGetQueryObjectui64(query, GL33C.GL_QUERY_RESULT);
		FREE.add(query);
		return value;
	}

	public static void reset() {
		TOTALS.clear();
		FRAME_NS.clear();
		skip = LATENCY;
	}

	public static void beginFrame() {
		var frame = FRAMES[index];
		if (frame.pending) {
			long length = -take(frame.begin) + take(frame.end);
			boolean count = skip == 0;
			if (count) {
				FRAME_NS.add(length);
			} else {
				skip--;
			}
			for (var span : frame.spans) {
				long ns = -take(span.begin) + take(span.end);
				if (count) {
					var total = TOTALS.computeIfAbsent(span.label, k -> new long[2]);
					total[0] += ns;
					total[1]++;
				}
			}
			frame.spans.clear();
			frame.pending = false;
		}
		frame.begin = stamp();
		openQuery = stamp();
		active = true;
	}

	public static void endFrame() {
		if (!active) {
			return;
		}
		cut();
		STACK.clear();
		var frame = FRAMES[index];
		frame.end = openQuery;
		frame.pending = true;
		active = false;
		index = (index + 1) % LATENCY;
	}

	/** Nested passes count only for themselves: opening one closes the time slice of its parent. */
	public static void beginPass(String label) {
		if (active) {
			cut();
			STACK.push(label);
		}
	}

	public static void endPass() {
		if (active && !STACK.isEmpty()) {
			cut();
			STACK.pop();
		}
	}

	private static void cut() {
		int now = stamp();
		FRAMES[index].spans.add(new Span(STACK.isEmpty() ? "(other)" : STACK.peek(), openQuery, now));
		openQuery = stamp();
	}

	public static List<Long> frames() {
		return FRAME_NS;
	}

	/** Average milliseconds per frame, by pass label. */
	public static Map<String, Double> perFrame() {
		var result = new LinkedHashMap<String, Double>();
		TOTALS.forEach((label, total) -> result.put(label, total[0] / 1e6 / Math.max(1, FRAME_NS.size())));
		return result;
	}
}
