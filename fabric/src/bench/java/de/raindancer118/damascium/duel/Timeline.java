package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** The time after a rebuild in pieces: how long frames take, which threads run and how fast the processor is. Only on Linux. */
final class Timeline {
	static final boolean WANTED = Boolean.getBoolean("duel.timeline");
	private static final long PIECE_MILLIS = 100;

	private record Piece(double from, double to, Map<String, Double> threads, double busy, double megahertz) {}

	private record Frame(double at, double ms) {}

	private static final List<Piece> PIECES = new ArrayList<>();
	private static final List<Frame> FRAMES = new ArrayList<>();
	private static long start;
	private static Thread watcher;

	private Timeline() {}

	static void start() {
		stop("");
		PIECES.clear();
		FRAMES.clear();
		start = System.nanoTime();
		watcher = new Thread(Timeline::watch, "Timeline");
		watcher.setDaemon(true);
		watcher.start();
	}

	static void frame(long now, long last) {
		if (watcher != null) {
			FRAMES.add(new Frame((now - start) / 1e9, (now - last) / 1e6));
		}
	}

	static void stop(String key) {
		if (watcher == null) {
			return;
		}
		watcher.interrupt();
		try {
			watcher.join();
		} catch (InterruptedException impossible) {
			throw new IllegalStateException(impossible);
		}
		watcher = null;
		System.out.println("DUEL " + key + " " + summary());
		for (var piece : PIECES) {
			var frames = FRAMES.stream().filter(frame -> frame.at >= piece.from && frame.at < piece.to).mapToDouble(Frame::ms)
					.summaryStatistics();
			System.out.println("TIME %s %.1f s: %d frames, %.2f ms, worst %.1f | %.0f MHz, all cores %.1f | %s".formatted(key, piece.from,
					frames.getCount(), frames.getAverage(), frames.getCount() == 0 ? 0 : frames.getMax(), piece.megahertz, piece.busy,
					piece.threads.entrySet().stream().map(entry -> String.format("%s %.2f", entry.getKey(), entry.getValue()))
							.collect(Collectors.joining("; "))));
		}
	}

	/** Slow ones count, however fast the others are. */
	private static String summary() {
		var sorted = FRAMES.stream().map(Frame::ms).sorted().toList();
		return String.format("%d frames, p99 %.1f ms, worst %.1f ms, over 16.7 ms %d, over 33 ms %d, together %.0f ms too late",
				sorted.size(), Quantile.ofSorted(sorted, .99), Quantile.ofSorted(sorted, 1),
				sorted.stream().filter(ms -> ms > 16.7).count(),
				sorted.stream().filter(ms -> ms > 33).count(), sorted.stream().mapToDouble(ms -> Math.max(0, ms - 16.7)).sum());
	}

	private static void watch() {
		try {
			var threads = threads();
			double busy = busy();
			double from = 0;
			while (true) {
				Thread.sleep(PIECE_MILLIS);
				double to = (System.nanoTime() - start) / 1e9;
				double length = to - from;
				var next = threads();
				double nextBusy = busy();
				var spent = new TreeMap<String, Double>();
				var before = threads;
				next.forEach((name, seconds) -> {
					double cores = (seconds - before.getOrDefault(name, 0D)) / length;
					if (cores > 0.05) {
						spent.put(name, cores);
					}
				});
				PIECES.add(new Piece(from, to, spent, (nextBusy - busy) / length, Breath.fastest("scaling_cur_freq") / 1e3));
				threads = next;
				busy = nextBusy;
				from = to;
			}
		} catch (InterruptedException stopped) {
			// Enough seen
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** In seconds, more exactly than {@link Costs#threads}. */
	private static Map<String, Double> threads() throws IOException {
		var spent = new TreeMap<String, Double>();
		try (var tasks = Files.newDirectoryStream(Path.of("/proc/self/task"))) {
			for (var task : tasks) {
				try {
					var name = Files.readString(task.resolve("comm")).strip().replaceAll("[0-9]+", "#");
					spent.merge(name, Long.parseLong(Files.readString(task.resolve("schedstat")).split(" ")[0]) / 1e9, Double::sum);
				} catch (IOException gone) {
					// It just ended
				}
			}
		}
		return spent;
	}

	/** Seconds of all cores together, for everything on this computer. */
	private static double busy() throws IOException {
		var fields = Files.readAllLines(Path.of("/proc/stat")).get(0).trim().split(" +");
		return (Long.parseLong(fields[1]) + Long.parseLong(fields[2]) + Long.parseLong(fields[3]) + Long.parseLong(fields[6])
				+ Long.parseLong(fields[7])) / 100D;
	}
}
