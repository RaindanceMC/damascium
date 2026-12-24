package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL44C;

/** The package does without LWJGL, so its numbers are compared with the real ones here. */
class GlNumbersTest {
	private static int gl(String name) throws ReflectiveOperationException {
		return GL44C.class.getField("GL_" + name).getInt(null);
	}

	@Test
	void textureFormats() throws ReflectiveOperationException {
		String[] pixels = {"RED", "RG", "RGB", "RGBA"};
		for (var format : TextureFormat.values()) {
			assertEquals(gl(format.name()), format.id, format.name());
			assertEquals(gl(pixels[format.channels - 1] + (format.integer ? "_INTEGER" : "")), format.pixels(), format.name());
		}
	}

	@Test
	void pixelData() throws ReflectiveOperationException {
		for (String format : List.of("RED", "RG", "RGB", "BGR", "RGBA", "BGRA", "RED_INTEGER", "RG_INTEGER", "RGB_INTEGER", "BGR_INTEGER",
				"RGBA_INTEGER", "BGRA_INTEGER")) {
			for (String type : List.of("BYTE", "UNSIGNED_BYTE", "SHORT", "UNSIGNED_SHORT", "INT", "UNSIGNED_INT", "FLOAT", "HALF_FLOAT",
					"UNSIGNED_BYTE_3_3_2", "UNSIGNED_BYTE_2_3_3_REV", "UNSIGNED_SHORT_5_6_5", "UNSIGNED_SHORT_5_6_5_REV",
					"UNSIGNED_SHORT_4_4_4_4", "UNSIGNED_SHORT_4_4_4_4_REV", "UNSIGNED_SHORT_5_5_5_1", "UNSIGNED_SHORT_1_5_5_5_REV",
					"UNSIGNED_INT_8_8_8_8", "UNSIGNED_INT_8_8_8_8_REV", "UNSIGNED_INT_10_10_10_2", "UNSIGNED_INT_2_10_10_10_REV",
					"UNSIGNED_INT_10F_11F_11F_REV", "UNSIGNED_INT_5_9_9_9_REV")) {
				var data = PixelData.of(format, type.toLowerCase());
				assertEquals(gl(format), data.format());
				assertEquals(gl(type), data.type());
			}
		}
		assertEquals(4, PixelData.of("RGBA", "UNSIGNED_BYTE").bytes());
		assertEquals(6, PixelData.of("RGB", "HALF_FLOAT").bytes());
		assertEquals(2, PixelData.of("RGB", "UNSIGNED_SHORT_5_6_5").bytes());
		assertNull(PixelData.of("RGBA", "NIBBLE"));
	}

	@Test
	void blendFactors() throws ReflectiveOperationException {
		for (String factor : List.of("ZERO", "ONE", "SRC_COLOR", "ONE_MINUS_SRC_COLOR", "SRC_ALPHA", "ONE_MINUS_SRC_ALPHA", "DST_ALPHA",
				"ONE_MINUS_DST_ALPHA", "DST_COLOR", "ONE_MINUS_DST_COLOR", "SRC_ALPHA_SATURATE")) {
			assertEquals(gl(factor), Blend.of(factor + " ONE").source(), factor);
		}
	}
}
