package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.Software;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class QuadMemoryTest {
	private static final int LIMIT = 1 << 22;
	private static final List<Integer> KINDS = List.of(QuadMemory.HEADS, QuadMemory.QUADS, QuadMemory.PLACES, QuadMemory.BITS,
			QuadMemory.BITS + 1);

	private GpuDevice device;
	private ComputeDevice card;

	@BeforeEach
	void open() throws BackendCreationException {
		device = Software.open();
		card = ComputeDevice.of(device);
		QuadMemory.deleteLeft();
	}

	@AfterEach
	void close() {
		QuadMemory.deleteLeft();
		ComputeDevice.wantsPages = true;
	}

	private QuadMemory memory(boolean isPaged, float quads) {
		ComputeDevice.wantsPages = isPaged;
		Assumptions.assumeTrue(card.hasPages() == isPaged);
		return QuadMemory.of(device, card, true, false, quads, 1, LIMIT);
	}

	private void fill(QuadMemory memory, int value) {
		var work = card.work();
		for (int kind : KINDS) {
			work.fill(memory.get(kind), 0, QuadMemory.bytes(kind, memory.capacity()), value);
		}
		work.finish();
	}

	/** @return per kind the first and the last number that belong to the quads from here to there */
	private int[] read(QuadMemory memory, int from, int to) {
		int count = 2 * KINDS.size();
		try (var back = device.createBuffer(() -> "back", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, 4L * count)) {
			var work = card.work();
			work.barrier();
			for (int kind : KINDS) {
				work.copy(memory.get(kind), QuadMemory.bytes(kind, from), back, 8L * kind, 4);
				work.copy(memory.get(kind), QuadMemory.bytes(kind, to) - 4, back, 8L * kind + 4, 4);
			}
			work.finish();
			return Software.read(back, count);
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void growsAndKeeps(boolean isPaged) {
		var memory = memory(isPaged, 0);
		fill(memory, 7);
		int before = memory.capacity();
		int after = Arena.grown(before, 0, isPaged, LIMIT);
		assertTrue(memory.grow(after));
		assertEquals(after, memory.capacity());
		for (int found : read(memory, 0, before)) {
			assertEquals(7, found);
		}
		int[] behind = read(memory, before, after);
		for (int i = 2 * QuadMemory.BITS; i < behind.length; i++) {
			assertEquals(0, behind[i], "nothing there was ever drawn");
		}
		memory.leave();
	}

	/** Shader packs on a card that cannot tell what is hidden. */
	@ParameterizedTest
	@CsvSource({"false, false, 2", "false, true, 3", "true, false, 5", "true, true, 6"})
	void hasOnlyWhatIsAskedFor(boolean isTested, boolean isMarked, int count) {
		var memory = QuadMemory.of(device, card, isTested, isMarked, 0, 1, LIMIT);
		assertEquals(count, memory.buffers().size());
		assertEquals(isMarked, memory.get(QuadMemory.MARKS) != null);
		assertEquals(isTested, memory.get(QuadMemory.PLACES) != null);
		assertTrue(memory.grow(Arena.grown(memory.capacity(), 0, memory.isPaged(), LIMIT)));
		memory.shrink(Quads.BLOCK);
		memory.leave();
	}

	/** What was there before it went must not look as if it had been drawn. */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void goesBackAndComesAgain(boolean isPaged) {
		var memory = memory(isPaged, 3 << 20);
		int before = memory.capacity();
		long bytes = memory.bytes();
		fill(memory, 7);
		memory.shrink(1 << 20);
		for (int frame = 0; frame < 4; frame++) {
			Software.submit();
		}
		if (isPaged) {
			assertTrue(memory.bytes() < bytes, "nothing went back");
			assertEquals(1 << 20, memory.capacity());
			assertTrue(memory.grow(before));
			int[] behind = read(memory, 1 << 20, before);
			for (int i = 2 * QuadMemory.BITS; i < behind.length; i++) {
				assertEquals(0, behind[i]);
			}
		} else {
			assertEquals(before, memory.capacity());
		}
		for (int found : read(memory, 0, 1 << 20)) {
			assertEquals(7, found);
		}
		memory.leave();
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void theNextOneStartsWithCleanBits(boolean isPaged) {
		var first = memory(isPaged, 2 << 20);
		fill(first, 7);
		var buffers = first.buffers();
		first.leave();
		var second = memory(isPaged, 2 << 20);
		assertEquals(buffers, second.buffers());
		int[] found = read(second, 0, second.capacity());
		for (int i = 2 * QuadMemory.BITS; i < found.length; i++) {
			assertEquals(0, found[i]);
		}
		second.leave();
	}
}
