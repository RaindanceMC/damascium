package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class SharpTest {
	private static final int TEXTURE = 7;
	private static final int SIZE = 8;
	private long pixels;

	@BeforeEach
	void paint() {
		pixels = MemoryUtil.nmemAllocChecked(4 * SIZE * SIZE);
		for (int i = 0; i < SIZE * SIZE; i++) {
			MemoryUtil.memPutInt(pixels + 4L * i, i % 3 == 0 ? 0x00FFFFFF : 0xFF123456);
		}
		Sharp.created(TEXTURE);
	}

	@AfterEach
	void clean() {
		MemoryUtil.nmemFree(pixels);
	}

	private void alpha(int x, int y, int alpha) {
		MemoryUtil.memPutByte(pixels + 4L * (y * SIZE + x) + 3, (byte) alpha);
	}

	private void upload() {
		Sharp.uploaded(TEXTURE, pixels, SIZE, SIZE, SIZE);
	}

	@Test
	void needsAnImageAndASize() {
		assertFalse(Sharp.is(TEXTURE));
		upload();
		assertFalse(Sharp.is(TEXTURE), "who knows what else is in there");
		Sharp.prepared(TEXTURE);
		assertFalse(Sharp.is(TEXTURE));
		upload();
		assertTrue(Sharp.is(TEXTURE));
		Sharp.created(TEXTURE);
		assertFalse(Sharp.is(TEXTURE));
	}

	@Test
	void anyOtherAlphaSpoilsIt() {
		for (int alpha = 1; alpha < 255; alpha++) {
			alpha(5, 6, alpha);
			Sharp.prepared(TEXTURE);
			upload();
			assertFalse(Sharp.is(TEXTURE), "alpha " + alpha);
			alpha(5, 6, 255);
			upload();
			assertFalse(Sharp.is(TEXTURE), "the first image may still show");
		}
	}

	@Test
	void onlyLooksAtWhatIsUploaded() {
		alpha(7, 0, 100);
		Sharp.prepared(TEXTURE);
		Sharp.uploaded(TEXTURE, pixels, 4, 4, SIZE);
		assertTrue(Sharp.is(TEXTURE));
	}

	@Test
	void otherFormatsAreUnknown() {
		Sharp.prepared(TEXTURE);
		Sharp.uploaded(TEXTURE, 0, SIZE, SIZE, SIZE);
		assertFalse(Sharp.is(TEXTURE));
	}

	@Test
	void givesUpOnMovingPictures() {
		Sharp.prepared(TEXTURE);
		for (int i = 0; i < 20; i++) {
			upload();
		}
		assertFalse(Sharp.is(TEXTURE));
	}
}
