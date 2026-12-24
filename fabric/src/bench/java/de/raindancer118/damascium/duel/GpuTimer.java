package de.raindancer118.damascium.duel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.opengl.GL33C;

/** Timestamps every named render pass and reads them back a few frames later, so measuring never stalls the GPU. */
public final class GpuTimer {
	private static final int LATENCY = 6;
	/** With Vulkan there is no OpenGL to ask, only the clock of the processor is left. */
	private static final boolean WORKS = !Loader.isLoaded("vulkanmod");

	private record Span(String label, int begin, int end) {}

	private static final class Frame {
		final List<Span> spans = new ArrayList<>();
		int begin;
		int end;
		/** Right before the swap, 0 without one. */
		int handed;
		long started;
		boolean pending;
	}

	private static final Frame[] FRAMES = new Frame[LATENCY];
	private static final List<Integer> FREE = new ArrayList<>();
	private static final Map<String, long[]> TOTALS = new LinkedHashMap<>();
	private static final List<Long> FRAME_NS = new ArrayList<>();
	private static final List<Long> DELAY_NS = new ArrayList<>();
	/** What the clock of the processor shows more than that of the graphics card. */
	private static long ahead;
	/** What Minecraft calls the part of the frame it is at, null without -Dduel.split=true. */
	private static String part;
	/** From the last thing drawn to the swap, and from there to the first of the next frame: the copies nobody else sees. */
	private static final long[] BETWEEN = new long[3];
	private static long handedBefore;
	private static final Map<String, Long> CPU = new LinkedHashMap<>();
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
		DELAY_NS.clear();
		CPU.clear();
		Arrays.fill(BETWEEN, 0);
		handedBefore = 0;
		ahead = WORKS ? System.nanoTime() - GL33C.glGetInteger64(GL33C.GL_TIMESTAMP) : 0;
		skip = LATENCY;
	}

	public static void beginFrame() {
		part = null;
		if (!WORKS) {
			return;
		}
		var frame = FRAMES[index];
		if (frame.pending) {
			collect(frame);
		}
		frame.started = System.nanoTime();
		frame.begin = stamp();
		openQuery = stamp();
		active = true;
		GpuCounter.beginFrame();
	}

	/** Reads the times of a frame that the graphics card has finished long ago. */
	private static void collect(Frame frame) {
		long finished = take(frame.end);
		long begun = take(frame.begin);
		long length = finished - begun;
		boolean count = skip == 0;
		long handed = frame.handed == 0 ? 0 : take(frame.handed);
		if (count && handed != 0 && handedBefore != 0) {
			BETWEEN[0] += begun - handedBefore;
			BETWEEN[1] += handed - finished;
			BETWEEN[2]++;
		}
		handedBefore = handed;
		frame.handed = 0;
		if (count) {
			FRAME_NS.add(length);
			DELAY_NS.add(finished + ahead - frame.started);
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

	/** Belongs to the frame that just ended. */
	public static void beforeSwap() {
		var frame = FRAMES[(index + LATENCY - 1) % LATENCY];
		if (frame.pending && frame.handed == 0) {
			frame.handed = stamp();
		}
	}

	public static String between() {
		long frames = Math.max(1, BETWEEN[2]);
		return String.format("to the swap %.3f; to the next frame %.3f; mean %.3f", BETWEEN[1] / 1e6 / frames, BETWEEN[0] / 1e6 / frames,
				FRAME_NS.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6);
	}

	public static void endFrame() {
		if (!active) {
			return;
		}
		cut();
		GpuCounter.endFrame();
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

	/** With -Dduel.split=true whatever has no pass of its own counts for the part of the frame that Minecraft names. */
	public static void part(String name) {
		if (active && STACK.isEmpty()) {
			cut();
		}
		part = name;
	}

	private static void cut() {
		int now = stamp();
		var label = STACK.isEmpty() ? part == null ? "(other)" : "(" + part + ")" : STACK.peek();
		FRAMES[index].spans.add(new Span(label, openQuery, now));
		GpuCounter.cut(label);
		openQuery = stamp();
	}

	/** Time the render thread spends in a named part, next to the GPU times. */
	public static void cpu(String label, long nanos) {
		CPU.merge(label, nanos, Long::sum);
	}

	public static Map<String, Long> cpuTotals() {
		return CPU;
	}

	public static List<Long> frames() {
		return FRAME_NS;
	}

	/** From the last look at mouse and keyboard, right before a frame starts, to the finished picture. */
	public static List<Long> delays() {
		return DELAY_NS;
	}

	/** Average milliseconds per frame, by pass label. */
	public static Map<String, Double> perFrame() {
		var result = new LinkedHashMap<String, Double>();
		TOTALS.forEach((label, total) -> result.put(label, total[0] / 1e6 / Math.max(1, FRAME_NS.size())));
		return result;
	}
}
