package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class CutoutTexturesTest {
	private static final int TEXTURE = 7;
	private static final int SIZE = 8;
	private long pixels;

	@BeforeEach
	void paint() {
		pixels = MemoryUtil.nmemAllocChecked(4 * SIZE * SIZE);
		for (int i = 0; i < SIZE * SIZE; i++) {
			MemoryUtil.memPutInt(pixels + 4L * i, i % 3 == 0 ? 0x00FFFFFF : 0xFF123456);
		}
		CutoutTextures.created(TEXTURE);
	}

	@AfterEach
	void clean() {
		MemoryUtil.nmemFree(pixels);
	}

	private void alpha(int x, int y, int alpha) {
		MemoryUtil.memPutByte(pixels + 4L * (y * SIZE + x) + 3, (byte) alpha);
	}

	private void upload() {
		CutoutTextures.uploaded(TEXTURE, pixels, SIZE, SIZE, SIZE);
	}

	@Test
	void needsAnImageAndASize() {
		assertFalse(CutoutTextures.isCutout(TEXTURE));
		upload();
		assertFalse(CutoutTextures.isCutout(TEXTURE), "who knows what else is in there");
		CutoutTextures.prepared(TEXTURE);
		assertFalse(CutoutTextures.isCutout(TEXTURE));
		upload();
		assertTrue(CutoutTextures.isCutout(TEXTURE));
		CutoutTextures.created(TEXTURE);
		assertFalse(CutoutTextures.isCutout(TEXTURE));
	}

	@Test
	void anyOtherAlphaSpoilsIt() {
		for (int alpha = 1; alpha < 255; alpha++) {
			alpha(5, 6, alpha);
			CutoutTextures.prepared(TEXTURE);
			upload();
			assertFalse(CutoutTextures.isCutout(TEXTURE), "alpha " + alpha);
			alpha(5, 6, 255);
			upload();
			assertFalse(CutoutTextures.isCutout(TEXTURE), "the first image may still show");
		}
	}

	@Test
	void onlyLooksAtWhatIsUploaded() {
		alpha(7, 0, 100);
		CutoutTextures.prepared(TEXTURE);
		CutoutTextures.uploaded(TEXTURE, pixels, 4, 4, SIZE);
		assertTrue(CutoutTextures.isCutout(TEXTURE));
	}

	@Test
	void otherFormatsAreUnknown() {
		CutoutTextures.prepared(TEXTURE);
		CutoutTextures.uploaded(TEXTURE, 0, SIZE, SIZE, SIZE);
		assertFalse(CutoutTextures.isCutout(TEXTURE));
	}

	@Test
	void givesUpOnMovingPictures() {
		CutoutTextures.prepared(TEXTURE);
		for (int i = 0; i < 20; i++) {
			upload();
		}
		assertFalse(CutoutTextures.isCutout(TEXTURE));
	}
}
