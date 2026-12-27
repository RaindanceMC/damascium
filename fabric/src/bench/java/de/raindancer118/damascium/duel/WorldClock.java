package de.raindancer118.damascium.duel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;

/**
 * Waits until the world is built and takes the time of it: until nothing in view is missing, and until the workers have nothing left to do
 * behind the player either. Most fighters only ever tell the former.
 */
final class WorldClock {
	/** So many frames in a row have to find everything built. */
	private static final int CALM_FRAMES = 60;
	/** Right after a rebuild has begun, the old world may still look finished. */
	private static final int FRAMES_TO_BEGIN = 20;
	private static final long MOST_NANOS = 120_000_000_000L;
	private static final long REPORT_NANOS = 250_000_000;

	private static final Stopwatch IN_VIEW = new Stopwatch();
	private static final Stopwatch EVERYTHING = new Stopwatch();
	private static long started;
	private static CpuTimes before = CpuTimes.now();
	private static long lastReport;

	/** What has to be true as well. */
	private static BooleanSupplier wish = () -> true;
	private static boolean isBehindWanted;
	private static int calmFrames;

	/** Milliseconds of the frames since a rebuild began. */
	private static final List<Double> FRAMES = new ArrayList<>();
	private static boolean isRebuilding;

	private WorldClock() {}

	static void start() {
		before = CpuTimes.now();
		started = System.nanoTime();
		IN_VIEW.start(started);
		EVERYTHING.start(started);
	}

	static double sinceStart() {
		return (System.nanoTime() - started) / 1e9;
	}

	// What to wait for before the next step

	/** Starts the clock and stops it when nothing in view is missing. */
	static void awaitWorld() {
		start();
		awaitView();
	}

	static void awaitView() {
		await(0);
	}

	/** To be called after the clock was started and the rebuild was ordered. */
	static void awaitRebuild() {
		await(FRAMES_TO_BEGIN);
	}

	static void awaitBehindToo() {
		isBehindWanted = true;
		awaitView();
	}

	/** Takes the time from now until the wish is fulfilled and nothing in view is missing. {@link #fulfilled} tells it. */
	static void awaitWish(BooleanSupplier wish) {
		WorldClock.wish = wish;
		beginRebuild();
		awaitWorld();
	}

	static String fulfilled() {
		wish = () -> true;
		endRebuild();
		return String.format("%.2f s |%s", IN_VIEW.seconds(), frames("during"));
	}

	/** The far terrain of Damascium says so itself, for that of others there is a pause. */
	static void awaitHorizon() {
		awaitHorizonWithout("more to come");
	}

	/** The far terrain may still be coarse, but there is something everywhere. */
	static void awaitOutline() {
		awaitHorizonWithout("with gaps");
	}

	private static void awaitHorizonWithout(String remark) {
		Steps.waitUntil(now -> now - started > MOST_NANOS
				|| !Minecraft.getInstance().levelRenderer.getSectionStatistics().contains(remark));
	}

	private static void await(int framesToBegin) {
		calmFrames = -framesToBegin;
		Steps.waitUntil(WorldClock::isBuilt);
	}

	private static boolean isBuilt(long now) {
		var renderer = Minecraft.getInstance().levelRenderer;
		boolean isBusy = renderer.getSectionStatistics().contains(", busy");
		boolean isBuilt = wish.getAsBoolean() && (Twin.isPack() ? !isBusy : renderer.hasRenderedAllSections());
		IN_VIEW.frame(now, !isBuilt);
		EVERYTHING.frame(now, !isBuilt || isBusy);
		isBuilt &= !isBehindWanted || !isBusy;
		calmFrames = isBuilt ? calmFrames + 1 : 0;
		if (Profile.WANTED && now - lastReport > REPORT_NANOS) {
			lastReport = now;
			System.out.println("WAIT %.2f s %s".formatted((now - started) / 1e9, renderer.getSectionStatistics()));
		}
		if (calmFrames < CALM_FRAMES && now - started < MOST_NANOS) {
			return false;
		}
		isBehindWanted = false;
		return true;
	}

	// The frames meanwhile

	static void beginRebuild() {
		FRAMES.clear();
		isRebuilding = true;
	}

	static void endRebuild() {
		isRebuilding = false;
	}

	static void frame(double ms) {
		if (isRebuilding) {
			FRAMES.add(ms);
		}
	}

	/** A loading screen in the middle of the game is time that somebody waits. */
	static void loadingFrame(long now, double ms) {
		IN_VIEW.frame(now, true);
		EVERYTHING.frame(now, true);
		frame(ms);
	}

	// What came out

	/** @return how long it took until nothing in view was missing, and what the threads did for it */
	static String costs() {
		var spent = CpuTimes.now().since(before);
		var text = new StringBuilder(String.format("%.2f s | cpu seconds", IN_VIEW.seconds()));
		spent.forEach((thread, seconds) -> {
			if (seconds > 0.02) {
				text.append(String.format(" %s %.2f;", thread, seconds));
			}
		});
		return text.toString();
	}

	/** @return seconds until the workers had nothing left to do */
	static double untilEverything() {
		return EVERYTHING.seconds();
	}

	/** Tells about the frames so far and forgets them. */
	static String frames(String when) {
		var sorted = FRAMES.stream().sorted().toList();
		FRAMES.clear();
		return String.format(" frames %s p99 %.2f ms, worst %.2f ms, %.0f fps;", when, Quantile.ofSorted(sorted, .99),
				Quantile.ofSorted(sorted, 1), 1000 * sorted.size() / sorted.stream().mapToDouble(d -> d).sum());
	}
}
