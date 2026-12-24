package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VisibilitySearchTest {
	private static final Vec3 CAMERA = new Vec3(100 * 16 + 8, 5 * 16 + 8, -50 * 16 + 8);

	private final Grid grid = ReachTest.grid(Grid.READY, Grid.OPEN);
	private final VisibilitySearch search = new VisibilitySearch(grid, false);

	@BeforeEach
	void look() {
		search.lookFrom(100, 5, -50, true);
	}

	private void await(Vec3 camera) throws InterruptedException {
		for (int i = 0; !search.update(camera, true); i++) {
			assertTrue(i < 1_000, "the search never ends");
			Thread.sleep(5);
		}
	}

	@Test
	void waitsUntilThereIsSomethingToSee() throws InterruptedException {
		assertFalse(search.update(CAMERA, false));
		Thread.sleep(50);
		assertFalse(search.update(CAMERA, false));
		assertNull(search.result());
		await(CAMERA);
		assertTrue(search.result().contains(grid.slot(100, 5, -50)));
		assertTrue(search.isDone());
	}

	@Test
	void changesComeLater() throws InterruptedException {
		await(CAMERA);
		var before = search.result();
		search.changed();
		assertFalse(search.isDone());
		await(CAMERA);
		assertTrue(search.result() != before && search.isDone());
	}

	/** What is missing in the picture is there in the same frame, even if a search for something older is still running. */
	@Test
	void changesInThePictureComeAtOnce() throws InterruptedException {
		int beyond = grid.slot(100, 0, -50);
		for (int x = 94; x <= 106; x++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(x, 1, z)] = 0;
			}
		}
		await(CAMERA);
		assertFalse(search.result().contains(beyond));
		search.changed();
		search.update(CAMERA, true);
		grid.sight[grid.slot(100, 1, -50)] = Grid.OPEN;
		search.changedInPicture();
		assertTrue(search.update(CAMERA, true));
		assertTrue(search.result().contains(beyond) && search.isDone());
	}

	@Test
	void neverShowsWhatWasFoundForAnotherPlace() throws InterruptedException {
		await(CAMERA);
		var farAway = CAMERA.add(40, 0, 0);
		assertFalse(search.result().holdsFor(farAway));
		search.lookFrom(103, 5, -50, true);
		assertTrue(search.update(farAway, true));
		assertTrue(search.result().holdsFor(farAway));
	}

	@Test
	void spectatorsInsideOfBlocksSeeCavesAtOnce() throws InterruptedException {
		await(CAMERA);
		search.lookFrom(100, 5, -50, false);
		assertTrue(search.update(CAMERA, true));
	}
}
