package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.shading.SurfaceMap.Kind;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class SurfaceMapTest {
	@Test
	void liesNextToItsTexture() {
		assertEquals(ResourceLocation.parse("a:textures/entity/bat_n.png"),
				Kind.NORMALS.file(ResourceLocation.parse("a:textures/entity/bat.png")));
		assertEquals(ResourceLocation.parse("a:textures/block/stone_s.png"),
				Kind.SPECULAR.fileOfSprite(ResourceLocation.parse("a:block/stone")));
	}

	@Test
	void takesTheMeanOfEachByte() {
		assertEquals(0xFF000000, SurfaceMap.mean(0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000));
		assertEquals(0x80402010, SurfaceMap.mean(0x00000000, 0xFF804020, 0xFF804020, 0x00000000));
		assertEquals(0x01010101, SurfaceMap.mean(0x01010101, 0x01010101, 0x00000000, 0x00000000));
	}

	@Test
	void fitsATextureOfAnotherSize() {
		try (var fine = new NativeImage(4, 4, true)) {
			fine.setPixelRGBA(1, 1, 0x11223344);
			fine.setPixelRGBA(3, 1, 0x55667788);
			try (var coarse = SurfaceMap.resized(fine, 2, 2)) {
				assertEquals(0x11223344, coarse.getPixelRGBA(0, 0));
				assertEquals(0x55667788, coarse.getPixelRGBA(1, 0));
			}
			try (var finer = SurfaceMap.resized(fine, 8, 8)) {
				assertEquals(0x11223344, finer.getPixelRGBA(2, 3));
				assertEquals(0, finer.getPixelRGBA(4, 3));
			}
		}
	}

	@Test
	void getsSmallerAsLongAsItCanBeHalved() {
		var sizes = SurfaceMap.sizes(new NativeImage(16, 48, true), 9);
		assertEquals(5, sizes.length);
		assertEquals(3, sizes[4].getHeight());
		for (var size : sizes) {
			size.close();
		}
	}
}
