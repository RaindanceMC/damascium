package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/** What happens if the graphics card is so full that the terrain cannot even begin. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NoMemoryTest {
	private static final int DISTANCE = 40;

	private static Place place;
	private static MeshStyle style;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Software.open();
		style = new MeshStyle(Looks.load(true), true, 2, null);
		var random = new Random(3);
		place = new Place(random, Place.landscape(random), 0.3, Place.biomes(random));
	}

	@AfterEach
	void end() {
		ComputeDevice.before = bytes -> {};
		Engine.end();
	}

	private static boolean begin() {
		return Engine.begin(place.level, (section, read) -> {}, DISTANCE, style);
	}

	@Test
	@Order(1)
	void beginsWithLess() {
		refuseEach(() -> 0);
	}

	/** Not where OpenGL is all there is, that does not tell. */
	@Test
	@Order(2)
	void nothingOfVainAttemptsStays() {
		refuseEach(Software::taken);
	}

	private static void refuseEach(LongSupplier taken) {
		assertTrue(begin());
		Engine.end();
		Software.submitAll();
		long before = taken.getAsLong();
		var left = new AtomicInteger();
		boolean isRefused = true;
		int refused = 0;
		for (; isRefused; refused++) {
			left.set(refused);
			ComputeDevice.before = QuadMemoryTest.refusing(left);
			assertTrue(begin());
			assertFalse(Engine.isOutdated());
			isRefused = left.get() < 0;
			assertEquals(isRefused, Engine.farthest() < DISTANCE, "buffer " + refused);
			assertTrue(Engine.farthest() >= VideoMemory.fewer(DISTANCE, DISTANCE));
			Engine.end();
			Engine.nextWorld();
			Software.submitAll();
			assertEquals(before, taken.getAsLong(), "buffer " + refused);
		}
		assertTrue(refused > 5, refused + " buffers");
	}

	/** Minecraft takes over for good, and is told to start again, because it left everything to us. */
	@Test
	@Order(3)
	void leavesItToMinecraft() {
		ComputeDevice.before = bytes -> {
			throw new GpuOutOfMemoryException("This is a test");
		};
		assertFalse(begin());
		assertNull(Engine.current());
		assertTrue(Engine.isMissing());
		assertTrue(Engine.isOutOfRoom());
		assertEquals(Distance.MINECRAFTS_MOST, Engine.farthest());
		assertTrue(Engine.isOutdated());
		assertFalse(Engine.isOutdated());
	}
}
