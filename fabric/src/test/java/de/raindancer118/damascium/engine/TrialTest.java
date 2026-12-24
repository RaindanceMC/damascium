package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntToLongFunction;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class TrialTest {
	/** @return how often the second way was taken in the last frames */
	private static int play(Trial trial, int frames, int last, IntToLongFunction first, IntToLongFunction second) {
		int taken = 0;
		for (int frame = 0; frame < frames; frame++) {
			boolean isSecond = trial.second();
			if (trial.wantsTime()) {
				trial.took(isSecond, (isSecond ? second : first).applyAsLong(frame));
			}
			if (isSecond && frame >= frames - last) {
				taken++;
			}
		}
		return taken;
	}

	/** Asking once costs five frames. */
	private static void assertMostly(boolean second, int taken) {
		assertTrue(second ? taken >= 95 : taken <= 5, taken + " of 100 frames took the second way");
	}

	@Test
	void staysWithTheFasterWay() {
		assertMostly(true, play(new Trial(), 200, 100, frame -> 3000, frame -> 2000));
		assertMostly(false, play(new Trial(), 200, 100, frame -> 2000, frame -> 3000));
	}

	@Test
	void outliersDecideNothing() {
		assertMostly(false, play(new Trial(), 400, 100, frame -> frame % 5 == 0 ? 90_000 : 2000, frame -> 3000));
	}

	@Test
	void changesItsMindRightAfterThePlaceChanged() {
		var trial = new Trial();
		play(trial, 200, 0, frame -> 2000, frame -> 3000);
		assertFalse(trial.second());
		assertMostly(true, play(trial, 200, 100, frame -> 5000, frame -> 3000));
		assertMostly(false, play(trial, 200, 100, frame -> 2000, frame -> 4500));
	}

	@Test
	void noticesThatOnlyTheOtherWayGotFaster() {
		var trial = new Trial();
		play(trial, 200, 0, frame -> 2000, frame -> 3000);
		assertMostly(true, play(trial, 2 * Trial.LONGEST_INTERVAL, 100, frame -> 2000, frame -> 1000));
	}

	/** Each frame of a world that is still being built takes longer than the last. */
	@Test
	void growingWorldsDoNotHideTheFasterWay() {
		var trial = new Trial();
		play(trial, 100, 0, frame -> 60L * (frame + 1), frame -> 30L * (frame + 1));
		int fast = play(trial, 100, 100, frame -> 6000, frame -> 3000);
		assertTrue(fast >= 90, fast + " of 100 frames took the fast way");
	}

	@Test
	void newShadersMayTakeAWhileToGetFast() {
		int[] used = {0};
		int fast = play(new Trial(), 400, 100, frame -> 6000, frame -> used[0]++ < 8 ? 9000 : 3000);
		assertTrue(fast >= 90, fast + " of 100 frames took the fast way");
	}

	@Test
	void lostAnswersAreAskedForAgain() {
		var trial = new Trial();
		for (int frame = 0; frame < 100; frame++) {
			boolean isSecond = trial.second();
			if (trial.wantsTime() && frame > 6) {
				trial.took(isSecond, isSecond ? 2000 : 3000);
			}
		}
		assertTrue(trial.second());
	}

	private static void look(Trial trial, double degrees) {
		trial.look(new Matrix4f().rotateX(0.2F).rotateY((float) Math.toRadians(degrees)));
	}

	/** The times are almost the same as before, so nothing else gives it away. */
	@Test
	void changesItsMindSoonAfterSomebodyLookedAround() {
		var trial = new Trial();
		look(trial, 0);
		play(trial, 5000, 0, frame -> 2000, frame -> 2200);
		look(trial, 3);
		assertMostly(false, play(trial, 200, 100, frame -> 2100, frame -> 2000));
		look(trial, 20);
		assertMostly(true, play(trial, 200, 100, frame -> 2100, frame -> 2000));
	}

	@Test
	void lookingAroundAllTheTimeCostsLittle() {
		for (int slower : new int[] {2100, 2500, 3000, 6000}) {
			var trial = new Trial();
			int frames = 100_000;
			int slow = 0;
			for (int frame = 0; frame < frames; frame += 10) {
				look(trial, frame / 20.0);
				slow += play(trial, 10, 10, i -> 2000, i -> slower);
			}
			double lost = slow * (slower - 2000.0) / (2000.0 * frames);
			assertTrue(lost < 0.02, 100 * lost + " % of the time lost with " + slower);
		}
	}

	/** So few that they do not even show in the slowest hundredth of the frames. */
	@Test
	void tryingCostsLittle() {
		int slow = play(new Trial(), 100_000, 100_000, frame -> 2000, frame -> 3000);
		assertTrue(slow < 1000, slow + " of 100000 frames took the slow way");
	}

	@Test
	void restlessPlacesAreNotAskedAboutAllTheTime() {
		int slow = play(new Trial(), 100_000, 100_000, frame -> frame / 100 % 2 == 0 ? 2000 : 4000, frame -> 9000);
		assertTrue(slow < 2000, slow + " of 100000 frames took the slow way");
	}

	@Test
	void onlyAFewFramesAreTimed() {
		var trial = new Trial();
		int timed = 0;
		for (int frame = 0; frame < 8000; frame++) {
			if (trial.wantsTime()) {
				timed++;
				trial.took(trial.second(), 1000);
			}
		}
		assertTrue(timed < 1200, timed + " of 8000 frames");
	}

	@Test
	void lateAnswersCountForTheWayTheyCameFrom() {
		var trial = new Trial();
		boolean[] ways = new boolean[4];
		boolean[] timed = new boolean[4];
		for (int frame = 0; frame < 400; frame++) {
			if (frame >= 4 && timed[frame % 4]) {
				boolean way = ways[frame % 4];
				trial.took(way, way ? 2000 : 3000);
			}
			ways[frame % 4] = trial.second();
			timed[frame % 4] = trial.wantsTime();
		}
		assertTrue(trial.second());
	}
}
