package de.raindancer118.damascium.duel;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

/** What the render thread does for new chunks, and how much of the slow frames that is. */
public enum Parts {
	/** Chunks from the server */
	ARRIVAL,
	/** Their light, which has its turn later in the frame */
	LIGHT,
	/** Meshes from the workers, and those of blocks that change at once */
	UPLOAD,
	/** What is in reach, and the list of it */
	REACH,
	/** Blocks for the workers */
	SCHEDULE,
	/** All of these but the first two, and the rest of what the landscape does */
	LANDSCAPE;

	static final boolean WANTED = Boolean.getBoolean("duel.parts");
	private static final int COUNT = values().length;
	private static long[] spent = new long[COUNT];
	private long since;

	public void begin() {
		since = System.nanoTime();
	}

	public void end() {
		spent[ordinal()] += System.nanoTime() - since;
	}

	/** @return nanoseconds for each since the last frame */
	static long[] take() {
		var taken = spent;
		spent = new long[COUNT];
		return taken;
	}

	/** Milliseconds in the slowest percent of the frames, then in all of them, each as the mean and the most. */
	static String of(List<Double> frames, List<long[]> parts) {
		double border = Duel.at(frames.stream().sorted().toList(), .99);
		var text = new StringJoiner(", ", " parts of the slowest/of all: ", ";");
		for (var part : values()) {
			double[] all = new double[frames.size()];
			double[] slowest = new double[frames.size()];
			int count = 0;
			for (int i = 0; i < all.length; i++) {
				all[i] = parts.get(i)[part.ordinal()] / 1e6;
				if (frames.get(i) >= border) {
					slowest[count++] = all[i];
				}
			}
			text.add(part.name().toLowerCase(Locale.ROOT) + " " + sum(Arrays.copyOf(slowest, count)) + "/" + sum(all));
		}
		return text.toString();
	}

	private static String sum(double[] values) {
		var sum = Arrays.stream(values).summaryStatistics();
		return String.format(Locale.ROOT, "%.3f most %.3f", sum.getAverage(), Math.max(0, sum.getMax()));
	}
}
