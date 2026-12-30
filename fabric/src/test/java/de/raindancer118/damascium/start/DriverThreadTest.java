package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DriverThreadTest {
	@Test
	void onlyTheDriverOfNvidiaHasThatThread() {
		assertTrue(DriverThread.isNvidia("NVIDIA Corporation"));
		assertFalse(DriverThread.isNvidia("AMD"));
		assertFalse(DriverThread.isNvidia("Mesa"));
		assertFalse(DriverThread.isNvidia(null));
	}
}
