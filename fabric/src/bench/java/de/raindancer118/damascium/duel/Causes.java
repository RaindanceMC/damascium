package de.raindancer118.damascium.duel;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

/** What happened during the frames that took much longer than the others. */
public enum Causes {
	TICK, GC, STORE, GROWTH, LIST, SEARCH;

	private static final List<GarbageCollectorMXBean> COLLECTORS = ManagementFactory.getGarbageCollectorMXBeans();
	private static int now;
	private static long collections;

	public void happened() {
		now |= 1 << ordinal();
	}

	/** @return one bit for each that happened since the last frame */
	static int take() {
		long before = collections;
		collections = 0;
		for (var collector : COLLECTORS) {
			collections += collector.getCollectionCount();
		}
		if (collections != before) {
			GC.happened();
		}
		int taken = now;
		now = 0;
		return taken;
	}

	/** Slow means twice as long as usual. For each cause: in how many slow frames, of how many frames. */
	static String of(List<Double> frames, List<Integer> causes) {
		double usual = Duel.at(frames.stream().sorted().toList(), .5);
		int slow = 0;
		int[] inSlow = new int[values().length];
		int[] inAll = new int[values().length];
		for (int i = 0; i < frames.size(); i++) {
			boolean isSlow = frames.get(i) > 2 * usual;
			slow += isSlow ? 1 : 0;
			for (var cause : values()) {
				int bit = causes.get(i) >> cause.ordinal() & 1;
				inAll[cause.ordinal()] += bit;
				inSlow[cause.ordinal()] += isSlow ? bit : 0;
			}
		}
		var text = new StringJoiner(", ", "slow " + slow + " of " + frames.size() + ": ", ";").setEmptyValue("");
		for (var cause : values()) {
			if (inAll[cause.ordinal()] > 0) {
				text.add(cause.name().toLowerCase(Locale.ROOT) + " " + inSlow[cause.ordinal()] + " of " + inAll[cause.ordinal()]);
			}
		}
		return text.toString();
	}
}
