package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Preset;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FoliageTest {
	private final Grid grid = new Grid(12, -4, 24);
	private final Foliage foliage = new Foliage(grid);
	private final Set<Long> thinned = new HashSet<>();
	private final Set<Long> filled = new HashSet<>();

	private void look(int x, int z, int holesWithin) {
		thinned.clear();
		filled.clear();
		grid.center(x, z, (first, columnX, columnZ) -> { });
		foliage.look(x, z, holesWithin, (columnX, columnZ, isFilled) -> (isFilled ? filled : thinned).add(Grid.column(columnX, columnZ)));
	}

	@Test
	void nothingIsFilledByDefault() {
		look(0, 0, Preset.EVERYWHERE);
		look(5, 0, Preset.EVERYWHERE);
		assertTrue(filled.isEmpty() && thinned.isEmpty());
		assertFalse(foliage.isFilled(17, 0));
	}

	@Test
	void onlyFarColumnsAreFilled() {
		look(0, 0, 4);
		assertFalse(foliage.isFilled(0, 0));
		assertFalse(foliage.isFilled(3, 0));
		assertTrue(foliage.isFilled(-7, 3));
		assertTrue(foliage.isFilled(12, 12));
	}

	@Test
	void everythingCanBeFilled() {
		look(0, 0, 0);
		assertTrue(foliage.isFilled(0, 0));
		assertEquals(27 * 27, filled.size());
	}

	@Test
	void goingBackAndForthChangesNothing() {
		look(0, 0, 4);
		look(1, 0, 4);
		look(0, 0, 4);
		assertTrue(filled.isEmpty() && thinned.isEmpty());
	}

	@Test
	void columnsComingCloserGetTheirHolesBack() {
		look(0, 0, 4);
		assertTrue(foliage.isFilled(8, 0));
		look(6, 0, 4);
		assertFalse(foliage.isFilled(8, 0));
		assertTrue(thinned.contains(Grid.column(8, 0)));
		assertTrue(filled.contains(Grid.column(-2, 0)));
	}

	@Test
	void switchingOffGivesAllHolesBack() {
		look(0, 0, 4);
		look(0, 0, Preset.EVERYWHERE);
		assertTrue(thinned.contains(Grid.column(12, 0)));
		assertFalse(foliage.isFilled(12, 0));
	}

	@Test
	void unknownColumnsAreNotFilled() {
		look(0, 0, 0);
		assertFalse(foliage.isFilled(100, 0));
	}
}
