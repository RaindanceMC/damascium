package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the graphics card does with its time, with -Dduel.split=true: everybody who gives names to parts of a frame, as Minecraft does for
 * its debuggers, gets a line. What lies between two marks counts for the name that was given last.
 */
public final class Split {
	public static final boolean IS_ON = Boolean.getBoolean("duel.split");
	private static final int FRAMES = 8;
	private static final int MARKS = 128;

	private static final class Frame {
		private final GpuQueryPool times = RenderSystem.getDevice().createTimestampQueryPool(MARKS);
		private final List<String> names = new ArrayList<>();
		private boolean isMeasured;
	}

	private static final Frame[] ALL = new Frame[FRAMES];
	private static final Deque<String> OPEN = new ArrayDeque<>();
	private static final Map<String, Double> SUMS = new TreeMap<>();
	private static int frame;
	private static int counted;
	private static double period;

	private Split() {}

	public static void begin(RenderPass pass, String name) {
		OPEN.push(name);
		mark(pass, name);
	}

	public static void end(RenderPass pass) {
		OPEN.poll();
		mark(pass, OPEN.isEmpty() ? "between passes" : OPEN.peek());
	}

	private static void mark(RenderPass pass, String name) {
		var now = now();
		if (now.names.size() < MARKS) {
			pass.writeTimestamp(now.times, now.names.size());
			now.names.add(name);
		}
	}

	private static Frame now() {
		int at = frame % FRAMES;
		if (ALL[at] == null) {
			ALL[at] = new Frame();
			period = RenderSystem.getDevice().getDeviceInfo().timestampPeriod() / 1e6;
		}
		return ALL[at];
	}

	/** Before the picture is shown. */
	static void nextFrame(boolean isMeasuring) {
		now().isMeasured = isMeasuring;
		frame++;
		OPEN.clear();
		var old = now();
		if (old.isMeasured && old.names.size() > 1) {
			var times = old.times.getValues(0, old.names.size());
			for (int i = 0; i + 1 < times.length; i++) {
				if (times[i].isPresent() && times[i + 1].isPresent()) {
					SUMS.merge(old.names.get(i), (times[i + 1].getAsLong() - times[i].getAsLong()) * period, Double::sum);
				}
			}
			counted++;
		}
		old.names.clear();
	}

	static void print(String key) {
		double all = SUMS.values().stream().mapToDouble(sum -> sum).sum();
		System.out.println("DUEL %-22s split %.3f ms".formatted(key, all / Math.max(1, counted)));
		SUMS.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(16)
				.forEach(part -> System.out
						.println("DUEL %-22s split   %-40s %.3f ms".formatted(key, part.getKey(), part.getValue() / counted)));
		SUMS.clear();
		counted = 0;
	}
}
