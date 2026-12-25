package de.raindancer118.damascium.shaders;

import java.util.Locale;

/** The formats that a pack may choose for its textures, with their OpenGL numbers. */
public enum TextureFormat {
	RGBA(0x1908, 4, false),
	R8(0x8229, 1, false), RG8(0x822B, 2, false), RGB8(0x8051, 3, false), RGBA8(0x8058, 4, false),
	R8_SNORM(0x8F94, 1, false), RG8_SNORM(0x8F95, 2, false), RGB8_SNORM(0x8F96, 3, false), RGBA8_SNORM(0x8F97, 4, false),
	R16(0x822A, 1, false), RG16(0x822C, 2, false), RGB16(0x8054, 3, false), RGBA16(0x805B, 4, false),
	R16_SNORM(0x8F98, 1, false), RG16_SNORM(0x8F99, 2, false), RGB16_SNORM(0x8F9A, 3, false), RGBA16_SNORM(0x8F9B, 4, false),
	R16F(0x822D, 1, false), RG16F(0x822F, 2, false), RGB16F(0x881B, 3, false), RGBA16F(0x881A, 4, false),
	R32F(0x822E, 1, false), RG32F(0x8230, 2, false), RGB32F(0x8815, 3, false), RGBA32F(0x8814, 4, false),
	R8I(0x8231, 1, true), RG8I(0x8237, 2, true), RGB8I(0x8D8F, 3, true), RGBA8I(0x8D8E, 4, true),
	R8UI(0x8232, 1, true), RG8UI(0x8238, 2, true), RGB8UI(0x8D7D, 3, true), RGBA8UI(0x8D7C, 4, true),
	R16I(0x8233, 1, true), RG16I(0x8239, 2, true), RGB16I(0x8D89, 3, true), RGBA16I(0x8D88, 4, true),
	R16UI(0x8234, 1, true), RG16UI(0x823A, 2, true), RGB16UI(0x8D77, 3, true), RGBA16UI(0x8D76, 4, true),
	R32I(0x8235, 1, true), RG32I(0x823B, 2, true), RGB32I(0x8D83, 3, true), RGBA32I(0x8D82, 4, true),
	R32UI(0x8236, 1, true), RG32UI(0x823C, 2, true), RGB32UI(0x8D71, 3, true), RGBA32UI(0x8D70, 4, true),
	RGBA2(0x8055, 4, false), RGBA4(0x8056, 4, false), R3_G3_B2(0x2A10, 3, false), RGB5_A1(0x8057, 4, false), RGB565(0x8D62, 3, false),
	RGB10_A2(0x8059, 4, false), RGB10_A2UI(0x906F, 4, true), R11F_G11F_B10F(0x8C3A, 3, false), RGB9_E5(0x8C3D, 3, false);

	/** GL_RED to GL_RGBA by the number of channels, then the same for whole numbers. */
	private static final int[] PIXELS = {0x1903, 0x8227, 0x1907, 0x1908};
	private static final int[] INTEGER_PIXELS = {0x8D94, 0x8228, 0x8D98, 0x8D99};

	/** What glTexImage calls the internal format. */
	public final int id;
	public final int channels;
	/** Read with usampler and isampler, which cannot blend between pixels. */
	public final boolean integer;

	TextureFormat(int id, int channels, boolean integer) {
		this.id = id;
		this.channels = channels;
		this.integer = integer;
	}

	/** How much a pixel takes on the graphics card. */
	public int bytes() {
		return switch (this) {
			case RGB10_A2, RGB10_A2UI, R11F_G11F_B10F, RGB9_E5 -> 4;
			default -> channels * (name().contains("32") ? 4 : name().contains("16") ? 2 : 1);
		};
	}

	/** GL_RED, GL_RGBA_INTEGER and so on, for the data that is uploaded. */
	public int pixels() {
		return (integer ? INTEGER_PIXELS : PIXELS)[channels - 1];
	}

	/** Or null. */
	static TextureFormat of(String name) {
		try {
			return valueOf(name.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException unknown) {
			return null;
		}
	}
}
