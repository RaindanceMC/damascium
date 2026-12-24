package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Watches for other programs computing on the same GPU: they would double every GPU time. */
final class GpuGuard {
	private static final long CALM = 1_500_000_000L;
	private static final long OWN = ProcessHandle.current().pid();
	/** nvidia-smi reports what happened within the last second. */
	private static final long WINDOW = 1_100_000_000L;
	private static final int LOAD = 5;
	private static final ConcurrentLinkedDeque<Long> LOADED = new ConcurrentLinkedDeque<>();
	private static volatile long lastForeign = System.nanoTime() - CALM;
	private static long budget = Long.getLong("duel.wait", 5400) * 1_000_000_000L;
	private static long waitingSince;

	static {
		Thread.ofPlatform().daemon().name("gpu guard").start(GpuGuard::watch);
	}

	private GpuGuard() {}

	/** Whether to hold the next measurement back. Slows the client down meanwhile, so the other program gets the GPU. */
	static boolean busy() {
		long now = System.nanoTime();
		if (now - lastForeign >= CALM || budget <= 0) {
			waitingSince = 0;
			return false;
		}
		if (waitingSince == 0) {
			System.out.println("DUEL waiting for the GPU");
		} else {
			budget -= now - waitingSince;
		}
		waitingSince = now;
		try {
			Thread.sleep(200);
		} catch (InterruptedException stop) {
			Thread.currentThread().interrupt();
		}
		return true;
	}

	/** How long to wait after a measurement until {@link #disturbed} knows about all of it. */
	static double delay() {
		return budget > 0 ? 2 * WINDOW / 1e9 : 0;
	}

	static boolean disturbed(long start, long end) {
		return budget > 0 && LOADED.stream().anyMatch(at -> at > start && at - WINDOW < end);
	}

	private static void watch() {
		try {
			var process = new ProcessBuilder("nvidia-smi", "pmon", "-s", "u", "-d", "1").redirectErrorStream(true).start();
			Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
			try (var lines = process.inputReader(StandardCharsets.UTF_8)) {
				for (String line; (line = lines.readLine()) != null;) {
					if (foreign(line.strip().split("\\s+"))) {
						lastForeign = System.nanoTime();
						LOADED.add(lastForeign);
						if (LOADED.size() > 1000) {
							LOADED.poll();
						}
					}
				}
			}
			System.out.println("DUEL cannot watch the GPU any longer");
		} catch (IOException failure) {
			System.out.println("DUEL cannot watch the GPU: " + failure);
		}
	}

	/** Clock and temperature right after a measurement. A GPU that throttles makes any comparison worthless. */
	static String state() {
		try {
			var process = new ProcessBuilder("nvidia-smi", "--query-gpu=clocks.gr,temperature.gpu", "--format=csv,noheader")
					.redirectErrorStream(true).start();
			return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip().replace(", ", " ") + "C";
		} catch (IOException failure) {
			return "?";
		}
	}

	/** Columns: card, process, kind, load of the cores in percent, ..., program. */
	private static boolean foreign(String[] part) {
		return part.length > 4 && part[3].matches("[0-9]+") && Integer.parseInt(part[3]) >= LOAD && !part[1].equals(Long.toString(OWN))
				&& !part[part.length - 1].matches("vela.*|gamescope.*");
	}
}
