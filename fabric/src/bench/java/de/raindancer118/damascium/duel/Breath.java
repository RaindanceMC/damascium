package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A laptop that was busy on all cores and on its graphics card may run at a quarter of its speed for two seconds after that. Whatever is
 * measured then says more about the laptop than about the mod, so the bench waits until it is over. Only on Linux.
 */
final class Breath {
	private static final Path CORES = Path.of("/sys/devices/system/cpu");
	private static final double ENOUGH = 0.35;
	private static final long STEADY_NANOS = 1_500_000_000;
	private static final long MOST_NANOS = 15_000_000_000L;
	private static final long PAUSE_NANOS = 100_000_000;

	private static long begin;
	private static long steadySince;
	private static long lastLook;

	private Breath() {
	}

	static void start() {
		begin = steadySince = System.nanoTime();
		lastLook = 0;
	}

	static boolean isCaught() {
		long now = System.nanoTime();
		if (now - lastLook >= PAUSE_NANOS) {
			lastLook = now;
			if (fastest("scaling_cur_freq") < ENOUGH * fastest("cpuinfo_max_freq")) {
				steadySince = now;
			}
		}
		return now - steadySince >= STEADY_NANOS || now - begin >= MOST_NANOS;
	}

	/** @return in kHz, 0 if nobody says it */
	static double fastest(String file) {
		double fastest = 0;
		try (var cores = Files.newDirectoryStream(CORES, "cpu[0-9]*")) {
			for (var core : cores) {
				fastest = Math.max(fastest, Long.parseLong(Files.readString(core.resolve("cpufreq").resolve(file)).strip()));
			}
		} catch (IOException unknown) {
			return 0;
		}
		return fastest;
	}
}
