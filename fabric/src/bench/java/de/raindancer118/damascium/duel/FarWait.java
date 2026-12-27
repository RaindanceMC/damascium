package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.horizon.Horizon;

/** How long it takes from entering a world that has been seen before until all of its far terrain is there: {@code -Dduel.far=true}. */
final class FarWait {
	private static final boolean IS_WANTED = Boolean.getBoolean("duel.far");
	private static final int ROUNDS = 2;

	private static double outline;

	private FarWait() {}

	static void plan(String name) {
		if (!IS_WANTED) {
			return;
		}
		for (int round = 0; round < ROUNDS; round++) {
			Steps.add(() -> {
				WorldClock.start();
				WorldClock.beginRebuild();
				Horizon.restart();
				WorldClock.awaitOutline();
			});
			Steps.add(() -> {
				outline = WorldClock.sinceStart();
				WorldClock.awaitHorizon();
			});
			Steps.add(() -> {
				WorldClock.endRebuild();
				System.out.println(
						"DUEL %-22s far terrain after %.2f s, without gaps after %.2f s |%s".formatted(name, WorldClock.sinceStart(),
								outline, WorldClock.frames("until then")));
			});
		}
	}
}
