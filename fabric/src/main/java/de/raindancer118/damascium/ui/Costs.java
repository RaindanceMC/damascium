package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.preview.Preview;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * Finds out how much longer a frame takes with each effect of the living world, where the player stands. One effect after the other runs
 * alone, and between two of them there is none, so a graphics card that gets warmer does not count as an effect.
 *
 * <p>While it runs, the settings have other values than the player has chosen. The pages go on showing the chosen ones, and {@link #stop}
 * puts them back.
 */
final class Costs {
	/** They need something to happen, and behind the settings nothing does. */
	private static final List<String> MOMENTS = List.of("waterCrowns", "boatWaves", "blockPieces", "mobPieces", "swingingDoors");
	private static final long SECOND = 1_000_000_000;
	/** Until there are as many leaves and sparks as usual. */
	private static final long APPEARING = 2 * SECOND;
	private static final long DISAPPEARING = SECOND * 3 / 10;
	/** Four ticks, so that each part has as many of them as the others. */
	private static final long PART = SECOND / 5;
	private static final int PARTS = 6;
	/** For the answers of the graphics card. */
	private static final long ANSWERING = SECOND * 3 / 20;
	/** Too few to say anything. */
	private static final int LEAST_PARTS = 3;

	/** Milliseconds. Two measurements of the same thing differ by this much, or by such a share of the frame. */
	private static final double SAME = 0.005;
	private static final double SAME_SHARE = 0.01;
	private static final double SURE = 3;

	/** Of the last time, 0 for what cannot be told apart from nothing. */
	private static final Map<String, Double> KNOWN = new HashMap<>();
	private static Costs running;

	private final Living chosen = Living.of(Settings.get());
	private final List<String> effects = Living.names().stream().filter(name -> !MOMENTS.contains(name)).toList();
	/** With an even number there is no effect, with an odd one that of half the number. */
	private int step;
	private final Meter.Tally[][] steps = new Meter.Tally[2 * effects.size() + 1][];
	/** Of this step. -1 before the first one and {@link #PARTS} after the last. */
	private int part;
	private long until;
	/** What this effect took when it was found to take something, until that is confirmed. Otherwise 0. */
	private double first;

	private Costs() {}

	/** @return whether there is a world to measure in, and effects in it */
	static boolean arePossible() {
		return Minecraft.getInstance().level != null && Effects.isPossible();
	}

	static boolean areRunning() {
		return running != null;
	}

	static void start() {
		stop();
		KNOWN.clear();
		// These frames would say nothing about the world
		Preview.close();
		running = new Costs();
		running.begin(0);
	}

	/** Puts back what the player has chosen. */
	static void stop() {
		if (running != null) {
			Meter.tally(null);
			running.chosen.apply(Settings.get());
			running = null;
			if (SettingsScreen.isPreview()) {
				Preview.open();
			}
		}
	}

	static void startOrStop() {
		if (running == null) {
			start();
		} else {
			stop();
		}
	}

	/** The sheet looks different from now on, which takes time as well. Begins again with the effect that is measured now. */
	static void disturb() {
		if (running != null) {
			int before = Math.max(0, running.step - 2 + running.step % 2);
			if (before > 0) {
				// The effect before this one is done
				running.steps[before - 1] = null;
			}
			running.first = 0;
			running.begin(before);
		}
	}

	/** To be called in each tick. A paused game leaves out the particles. */
	static void tick(Minecraft game) {
		if (running != null && game.isPaused()) {
			game.particleEngine.tick();
			game.levelRenderer.tickRain(game.gameRenderer.getMainCamera());
		}
	}

	/** To be called in each frame. */
	static void frame() {
		if (running != null) {
			running.advance(System.nanoTime());
		}
	}

	private void begin(int step) {
		Meter.tally(null);
		this.step = step;
		part = -1;
		steps[step] = new Meter.Tally[PARTS];
		(step % 2 == 0 ? Living.NONE : Living.only(effects.get(step / 2))).apply(Settings.get());
		until = System.nanoTime() + (step % 2 == 0 ? DISAPPEARING : APPEARING);
	}

	private void advance(long now) {
		if (now < until) {
			return;
		}
		part++;
		if (part < PARTS) {
			steps[step][part] = new Meter.Tally();
			Meter.tally(steps[step][part]);
			until = now + PART;
		} else if (part == PARTS) {
			Meter.tally(null);
			until = now + ANSWERING;
		} else if (step == 0 || step % 2 == 1 || steps[step - 1] == null) {
			begin(step + 1);
		} else {
			finish(effects.get(step / 2 - 1), difference(steps[step - 2], steps[step - 1], steps[step]));
		}
	}

	/** Another program may have been busy just then, so whatever takes something has to do it twice. */
	private void finish(String effect, double millis) {
		if (millis > 0 && first == 0) {
			first = millis;
			steps[step - 2] = steps[step];
			begin(step - 1);
			return;
		}
		KNOWN.put(effect, Math.min(first, millis));
		first = 0;
		if (step + 1 < steps.length) {
			begin(step + 1);
		} else {
			stop();
		}
	}

	/** Of the processor or of the graphics card, whichever has more to do with it. */
	private static double difference(Meter.Tally[] before, Meter.Tally[] with, Meter.Tally[] after) {
		double cpu = difference(cpuMillis(before), cpuMillis(with), cpuMillis(after));
		double gpu = difference(gpuMillis(before), gpuMillis(with), gpuMillis(after));
		return Math.max(cpu, gpu);
	}

	private static double[] cpuMillis(Meter.Tally[] parts) {
		return Arrays.stream(parts).filter(part -> part.frames > 0).mapToDouble(part -> part.cpuNanos / 1e6 / part.frames).toArray();
	}

	private static double[] gpuMillis(Meter.Tally[] parts) {
		return Arrays.stream(parts).filter(part -> part.frames > 0).mapToDouble(part -> part.gpuNanos / 1e6 / part.frames).toArray();
	}

	/**
	 * @param before and after what the parts took without the effect
	 * @return how much more it is with it, or 0 if that may as well be chance or if it is less
	 */
	static double difference(double[] before, double[] with, double[] after) {
		if (Math.min(before.length, Math.min(with.length, after.length)) < LEAST_PARTS) {
			return 0;
		}
		double usual = (median(before) + median(after)) / 2;
		double more = median(with) - usual;
		double chance = Math.sqrt(square(error(with)) + (square(error(before)) + square(error(after))) / 4);
		double drift = Math.abs(median(after) - median(before)) / 2;
		return more > Math.max(SURE * chance + drift, Math.max(SAME, SAME_SHARE * usual)) ? more : 0;
	}

	private static double square(double value) {
		return value * value;
	}

	private static double median(double[] values) {
		var sorted = values.clone();
		Arrays.sort(sorted);
		int half = sorted.length / 2;
		return sorted.length % 2 == 1 ? sorted[half] : (sorted[half - 1] + sorted[half]) / 2;
	}

	/** How far the median of so few values is off, usually. A single hitch does not make it larger. */
	private static double error(double[] values) {
		double middle = median(values);
		return 1.86 * median(Arrays.stream(values).map(value -> Math.abs(value - middle)).toArray()) / Math.sqrt(values.length);
	}

	/** @return what the player has chosen, whatever is measured at the moment */
	static Living chosen(Settings settings) {
		return running == null ? Living.of(settings) : running.chosen;
	}

	/** @return which one of how many effects it is the turn of, or nothing */
	static String progress() {
		return running == null ? ""
				: Words.of("cost.progress", Math.min(running.step / 2 + 1, running.effects.size()), running.effects.size());
	}

	/** @return what stands next to an effect, which is nothing as long as nobody knows */
	static String of(String effect) {
		if (running != null && running.step % 2 == 1 && running.effects.get(running.step / 2).equals(effect)) {
			return Words.of("settings.measuring");
		}
		if (MOMENTS.contains(effect)) {
			return running == null && KNOWN.isEmpty() ? "" : Words.of("cost.moments");
		}
		var millis = KNOWN.get(effect);
		if (millis == null) {
			return "";
		}
		return millis == 0 ? Words.of("cost.tooLittle") : Words.of("cost.millis", Words.hundredths(millis));
	}
}
