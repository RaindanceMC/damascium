package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class HiddenPlacesTest {
	private static HiddenPlaces hide(HiddenPlaces.Place... places) {
		return new HiddenPlaces(List.of(places));
	}

	@Test
	void everyChunkThatIsTouchedIsHidden() {
		var random = new Random(7);
		for (int i = 0; i < 300; i++) {
			var place = new HiddenPlaces.Place("base", random.nextInt(400) - 200, random.nextInt(400) - 200, 1 + random.nextInt(60));
			var hidden = hide(place);
			for (int chunkX = -20; chunkX < 20; chunkX++) {
				for (int chunkZ = -20; chunkZ < 20; chunkZ++) {
					boolean isTouched = false;
					for (int block = 0; block < 256; block++) {
						double x = (chunkX << 4) + (block & 15) - place.x();
						double z = (chunkZ << 4) + (block >> 4) - place.z();
						isTouched |= x * x + z * z <= (double) place.radius() * place.radius();
					}
					assertEquals(isTouched, hidden.hasChunk(chunkX, chunkZ));
				}
			}
		}
	}

	@Test
	void tilesOfAllSizesKnowIt() {
		var hidden = hide(new HiddenPlaces.Place("base", -1000, 3000, 20));
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			long tile = TileKey.at(level, -1000, 3000);
			assertTrue(hidden.touches(tile));
			assertFalse(hidden.touches(TileKey.of(level, TileKey.x(tile) + 2, TileKey.z(tile))));
		}
	}

	/** The tiles on the disk belong to one list of places only. */
	@Test
	void anotherListHasAnotherMark() {
		var one = new HiddenPlaces.Place("a", 1, 2, 30);
		var two = new HiddenPlaces.Place("b", 5, 2, 30);
		assertEquals(hide(one, two).mark(), hide(two, one).mark());
		assertEquals(hide(one).mark(), hide(new HiddenPlaces.Place("renamed", 1, 2, 30)).mark());
		assertNotEquals(hide(one).mark(), hide(one, two).mark());
		assertNotEquals(hide(one).mark(), hide(two).mark());
		assertEquals("", hide().mark());
	}
}
