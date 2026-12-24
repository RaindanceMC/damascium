package de.raindancer118.damascium.bench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Watches for other programs computing on the same GPU: they would double every GPU time. */
final class GpuGuard {
	private static final long CALM = 1_500_000_000L;
	private static final long OWN = ProcessHandle.current().pid();
	private static volatile long lastForeign = System.nanoTime() - CALM;
	private static long budget = Long.getLong("damascium.bench.wait", 5400) * 1_000_000_000L;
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
			System.out.println("BENCH waiting for the GPU");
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

	static boolean disturbedSince(long start) {
		return budget > 0 && lastForeign > start;
	}

	private static void watch() {
		try {
			while (true) {
				var process = new ProcessBuilder("nvidia-smi", "--query-compute-apps=pid,name", "--format=csv,noheader")
						.redirectErrorStream(true).start();
				var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
				if (output.lines().anyMatch(GpuGuard::foreign)) {
					lastForeign = System.nanoTime();
				}
				Thread.sleep(300);
			}
		} catch (IOException | InterruptedException failure) {
			System.out.println("BENCH cannot watch the GPU: " + failure);
		}
	}

	private static boolean foreign(String line) {
		var part = line.split(", ", 2);
		return part.length == 2 && !part[0].equals(Long.toString(OWN)) && !part[1].matches(".*(vela|gamescope).*");
	}
}
