package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Keeps an eye on how fast the graphics card runs. That of a laptop shares its power with the processor and may fall to two thirds of its
 * speed for a while, and then a number says nothing about the mod.
 */
final class GpuClock {
	private record Sample(long at, int megahertz) {}

	private static final int KEPT = 4000;
	private static final ConcurrentLinkedDeque<Sample> SAMPLES = new ConcurrentLinkedDeque<>();
	private static volatile int fastest;

	private GpuClock() {}

	static void start() {
		Thread.ofPlatform().daemon().name("gpu clock").start(GpuClock::watch);
	}

	private static void watch() {
		try {
			var process = new ProcessBuilder("nvidia-smi", "--query-gpu=clocks.gr,clocks.max.gr", "--format=csv,noheader,nounits", "-lms",
					"250")
					.redirectErrorStream(true).start();
			Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
			try (var lines = process.inputReader(StandardCharsets.UTF_8)) {
				for (String line; (line = lines.readLine()) != null;) {
					var parts = line.split(", ");
					SAMPLES.add(new Sample(System.nanoTime(), Integer.parseInt(parts[0].strip())));
					fastest = Integer.parseInt(parts[1].strip());
					if (SAMPLES.size() > KEPT) {
						SAMPLES.poll();
					}
				}
			}
		} catch (IOException | RuntimeException unknown) {
			System.out.println("DUEL cannot watch the clock of the graphics card: " + unknown);
		}
	}

	/** @return its mean in that time, 0 if nobody knows */
	static int mean(long from, long to) {
		return (int) SAMPLES.stream().filter(sample -> sample.at >= from && sample.at <= to).mapToInt(Sample::megahertz).average()
				.orElse(0);
	}

	/** Whether it could run a good deal faster than so. */
	static boolean isSlow(int megahertz) {
		return megahertz > 0 && megahertz < 0.9 * fastest;
	}
}
