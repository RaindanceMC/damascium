package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.Software;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/** What sends the leaves, drops and splinters to the graphics card. {@link PipelinesTest} says whether that can draw them. */
class SwarmPainterTest {
	private static final int MANY = 1000;

	private static GpuDevice device;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		device = Software.open();
	}

	@AfterEach
	void end() {
		ComputeDevice.before = bytes -> {};
	}

	private static void draw(SwarmPainter painter, long memory, int count) {
		painter.draw(memory, count, true, 0, 0, 0, 1);
	}

	/** Another world may try again. */
	@Test
	void goesOnAfterItGotNoMemory() {
		var painter = new SwarmPainter(false);
		var before = device.getLastDebugMessages();
		long memory = MemoryUtil.nmemCallocChecked(MANY, SwarmPainter.BYTES);
		draw(painter, memory, 10);
		ComputeDevice.before = QuadMemoryTest.refusing(new AtomicInteger());
		assertThrows(GpuOutOfMemoryException.class, () -> draw(painter, memory, MANY));
		draw(painter, memory, 10);
		draw(painter, memory, MANY);
		Software.submit();
		MemoryUtil.nmemFree(memory);
		assertEquals(before, device.getLastDebugMessages());
	}
}
