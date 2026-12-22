package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class EmptyStorageTest {
	@Test
	void everySizeIsTheOneAskedFor() {
		for (int size = 1; size < 5000; size++) {
			assertEquals(size, EmptyStorage.of(size).getSize());
		}
		assertSame(EmptyStorage.of(4096), EmptyStorage.of(4096));
		assertSame(EmptyStorage.of(64), EmptyStorage.of(64));
	}
}
