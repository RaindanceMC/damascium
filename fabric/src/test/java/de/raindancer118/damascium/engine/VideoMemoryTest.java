package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VideoMemoryTest {
	private static final long GIGABYTE = 1L << 30;

	@Test
	void takesHalfOfTheCardWhateverOthersHold() {
		assertTrue(VideoMemory.hasRoom(3 * GIGABYTE / 2, 4 * GIGABYTE, 0));
		assertFalse(VideoMemory.hasRoom(5 * GIGABYTE / 2, 4 * GIGABYTE, GIGABYTE / 8));
		assertTrue(VideoMemory.hasRoom(5 * GIGABYTE / 2, 4 * GIGABYTE, GIGABYTE));
	}

	@Test
	void leavesSomethingForTheRest() {
		assertTrue(VideoMemory.hasRoom(24 * GIGABYTE, 32 * GIGABYTE, 5 * GIGABYTE));
		assertFalse(VideoMemory.hasRoom(28 * GIGABYTE, 32 * GIGABYTE, GIGABYTE));
	}

	/** Those take ordinary memory as well, but only tell about the small part that is set aside for them. */
	@Test
	void trustsCardsWithoutMemoryOfTheirOwn() {
		assertTrue(VideoMemory.hasRoom(3 * GIGABYTE / 2, GIGABYTE / 2, 0));
		assertTrue(VideoMemory.hasRoom(3 * GIGABYTE, GIGABYTE, 0));
		assertEquals(Long.MAX_VALUE, VideoMemory.left(GIGABYTE / 2, 0));
	}

	@Test
	void onlyKnowsWhatIsLeftOnCardsWithMemoryOfTheirOwn() {
		assertEquals(GIGABYTE / 8, VideoMemory.left(4 * GIGABYTE, GIGABYTE / 8));
		assertEquals(Long.MAX_VALUE, VideoMemory.left(0, GIGABYTE / 8));
	}

	/** Mesa 26.2 answers with whatever was in its memory before if the processor draws. */
	@Test
	void doesNotAskWithoutACard() {
		assertFalse(VideoMemory.isCard("llvmpipe (LLVM 22.1.2, 256 bits)"));
		assertFalse(VideoMemory.isCard("softpipe"));
		assertTrue(VideoMemory.isCard("Quadro T1000/PCIe/SSE2"));
		assertTrue(VideoMemory.isCard("AMD Radeon RX 7600 (radeonsi, navi33, LLVM 22.1.2, DRM 3.64)"));
	}

	@Test
	void triesFewerChunksUntilThereAreEnough() {
		for (int distance = VideoMemory.ENOUGH + 1; distance <= 128; distance++) {
			for (int radius = 0; radius <= distance; radius++) {
				int fewer = VideoMemory.fewer(distance, radius);
				assertTrue(fewer >= VideoMemory.ENOUGH && fewer < distance);
			}
		}
		assertEquals(70, VideoMemory.fewer(128, 71));
		assertEquals(112, VideoMemory.fewer(128, 128));
	}

	@Test
	void reservesWhatTheDriverCan() {
		assertEquals(16 * GIGABYTE, VideoMemory.reservable(16 * GIGABYTE, size -> true));
		assertEquals(4 * GIGABYTE - (1 << 24), VideoMemory.reservable(16 * GIGABYTE, size -> size < 4 * GIGABYTE));
		assertEquals(2 * GIGABYTE, VideoMemory.reservable(16 * GIGABYTE, size -> false));
		assertEquals(3 * GIGABYTE, VideoMemory.reservable(3 * GIGABYTE, size -> true));
		assertEquals(2 * GIGABYTE, VideoMemory.reservable(3 * GIGABYTE, size -> false));
	}

	@Test
	void asksNobodyWhereNobodyKnows() {
		assertTrue(VideoMemory.hasRoom(3 * GIGABYTE, 0, Long.MAX_VALUE));
	}

	@Test
	void packsLeaveHalfOfTheCard() {
		assertTrue(VideoMemory.isLargeEnough(GIGABYTE, 4 * GIGABYTE));
		assertFalse(VideoMemory.isLargeEnough(3 * GIGABYTE, 4 * GIGABYTE));
		assertTrue(VideoMemory.isLargeEnough(3 * GIGABYTE, 0));
	}
}
