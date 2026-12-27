package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.Software;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** When the land beyond the render distance begins although the world has begun long ago. */
class GameAroundTest {
	private final int horizon = Settings.get().horizon;

	@BeforeEach
	void open() throws Exception {
		Software.open();
		Settings.get().horizon = 64;
		// With pages there is no buffer to refuse
		ComputeDevice.wantsPages = false;
	}

	@AfterEach
	void close() {
		ComputeDevice.before = bytes -> {};
		ComputeDevice.wantsPages = true;
		Settings.get().horizon = horizon;
		GameAround.change();
	}

	@Test
	void withoutMemoryItWaitsForTheNextWorld() {
		ComputeDevice.before = bytes -> {
			throw new GpuOutOfMemoryException("This is a test");
		};
		assertFalse(GameAround.haveRoom());
		assertTrue(Horizon.isOn());
		assertDoesNotThrow(GameAround::looksChanged);
		GameAround.change();
		// Now it asks for the world, and there is no game
		assertThrows(NullPointerException.class, GameAround::looksChanged);
	}
}
