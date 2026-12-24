package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.engine.Proof;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Takes the time of every frame for some seconds and prints a line about them. Repeats that if another program used the graphics card
 * meanwhile.
 */
final class Measurement {
	private static final double SECONDS = Double.parseDouble(System.getProperty("duel.seconds", "3"));
	private static final double PAUSE_AFTER_FLIGHT = 8;
	/** Other threads count from this share of a core on. */
	private static final double WORTH_TELLING = 0.05;
	/** From this share on the server does not wait for the next tick, it goes round in circles. */
	private static final double NEVER_ASLEEP = 0.95;

	private static boolean isRunning;
	private static long started;
	private static Map<String, Double> threads = Map.of();

	// One entry per frame
	private static final List<Double> FRAMES = new ArrayList<>();
	private static final List<Integer> CAUSES = new ArrayList<>();
	private static final List<long[]> PARTS = new ArrayList<>();
	private static final List<Double> CPU = new ArrayList<>();

	// One entry per tick of the client, twenty per second
	private static final List<Double> TICKS = new ArrayList<>();
	private static final List<Double> FRAMES_WITH_TICK = new ArrayList<>();
	private static boolean hasTicked;
	private static long animationNanos;

	private Measurement() {}

	static double seconds() {
		return SECONDS;
	}

	static boolean isRunning() {
		return isRunning;
	}

	/** @return how many were measured so far */
	static int frames() {
		return FRAMES.size();
	}

	// From the mixins and from the end of every frame

	static void tick(long nanos) {
		if (isRunning) {
			TICKS.add(nanos / 1e6);
			hasTicked = true;
		}
	}

	static void animation(long nanos) {
		animationNanos += isRunning ? nanos : 0;
	}

	static void cpuFrame(long nanos) {
		if (isRunning) {
			CPU.add(nanos / 1e6);
		}
	}

	/**
	 * @param causes what {@link Causes} says about it
	 * @param parts what {@link Parts} says about it
	 */
	static void frame(double ms, int causes, long[] parts) {
		if (!isRunning) {
			return;
		}
		FRAMES.add(ms);
		CAUSES.add(causes);
		PARTS.add(parts);
		if (hasTicked) {
			FRAMES_WITH_TICK.add(ms);
			hasTicked = false;
		}
		Profile.frame(ms);
	}

	// The measurement itself, as steps

	static void begin(String key, Spot spot) {
		if (GpuGuard.busy()) {
			Steps.addFirst(() -> begin(key, spot));
			return;
		}
		if (spot.isFlight()) {
			Motion.takeOff(spot);
		} else if (Motion.isTurning()) {
			// After waiting for the card it would measure another part of the circle
			Motion.turn(spot.yaw());
		}
		Steps.pause(0.5);
		Steps.addFirst(() -> run(key, spot));
	}

	private static void run(String key, Spot spot) {
		GpuTimer.reset();
		FRAMES.clear();
		CAUSES.clear();
		PARTS.clear();
		CPU.clear();
		TICKS.clear();
		FRAMES_WITH_TICK.clear();
		animationNanos = 0;
		threads = Costs.threads();
		started = System.nanoTime();
		isRunning = true;
		if (Duel.PROOF) {
			Proof.result();
		}
		Profile.begin();
		Steps.pause(SECONDS);
		Steps.addFirst(() -> finish(key, spot));
	}

	private static void finish(String key, Spot spot) {
		isRunning = false;
		long start = started, end = System.nanoTime();
		Profile.end(key);
		Timeline.stop(key);
		if (Stock.WANTED) {
			Stock.print();
		}
		if (spot.isFlight()) {
			Motion.returnToStart(spot);
		}
		var text = report(key, (end - start) / 1e9);
		Steps.pause(Math.max(spot.isFlight() ? PAUSE_AFTER_FLIGHT : 0, GpuGuard.delay()));
		Steps.addFirst(() -> {
			if (GpuGuard.disturbed(start, end)) {
				begin(key, spot);
				return;
			}
			System.out.println(text);
			if (GpuCounter.WANTED) {
				GpuCounter.report(key);
			}
		});
	}

	private static String report(String key, double seconds) {
		double mean = FRAMES.stream().mapToDouble(d -> d).average().orElse(0);
		var text = new StringBuilder(String.format("DUEL %-22s frame %.3f ms  fps %.0f  p99 %.2f ms  cpu %.3f ms  gpu %.3f ms  %s |", key,
				mean, 1000 / mean, Quantile.of(FRAMES, .99), Quantile.of(CPU, .5), Quantile.of(milliseconds(GpuTimer.frames()), .5),
				GpuGuard.state()));
		text.append(String.format(" input delay %.3f ms;", Quantile.of(milliseconds(GpuTimer.delays()), .5)));
		text.append(" ").append(Causes.of(FRAMES, CAUSES));
		if (Parts.WANTED) {
			text.append(Parts.of(FRAMES, PARTS));
		}
		text.append(String.format(" with a tick %.2f; tick %.2f; its textures %.2f;", Quantile.of(FRAMES_WITH_TICK, .5),
				Quantile.of(TICKS, .5), animationNanos / 1e6 / Math.max(1, TICKS.size())));
		GpuTimer.perFrame().forEach((label, ms) -> text.append(String.format(" %s %.3f;", label, ms)));
		text.append(" ").append(GpuTimer.between()).append(";");
		text.append(otherThreads(seconds));
		GpuTimer.cpuTotals().forEach((label, ns) -> text.append(String.format(" cpu:%s %.3f;", label, ns / 1e6 / FRAMES.size())));
		if (Duel.PROOF) {
			text.append("\nDUEL ").append(key).append(' ').append(Proof.result());
		}
		return text.toString();
	}

	/** Whatever else ran at the same time took power and memory from the frames. */
	private static String otherThreads(double seconds) {
		var text = new StringBuilder();
		Costs.threads().forEach((name, spent) -> {
			double more = spent - threads.getOrDefault(name, 0D);
			if (more > WORTH_TELLING * seconds) {
				text.append(String.format(" thread:%s %.2f s;", name, more));
			}
			if (more > NEVER_ASLEEP * seconds && name.equals("Server thread")) {
				text.append(" the server never sleeps;");
			}
		});
		return text.toString();
	}

	private static List<Double> milliseconds(List<Long> nanos) {
		return nanos.stream().map(n -> n / 1e6).toList();
	}
}
