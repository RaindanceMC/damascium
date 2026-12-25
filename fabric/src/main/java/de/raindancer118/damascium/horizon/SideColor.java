package de.raindancer118.damascium.horizon;

/**
 * The color of one side of a block from far away: light that is always the same, and light that takes the tint of the biome.
 *
 * @param coverage how much of the side there is
 */
record SideColor(float red, float green, float blue, float tintedRed, float tintedGreen, float tintedBlue, float coverage) {
	static final SideColor NONE = new SideColor(0, 0, 0, 0, 0, 0, 0);

	/** @param area how much of the side the texture goes over, 1 for all of it */
	SideColor with(TextureMean texture, float area, boolean isTinted) {
		float above = Math.min(1, area) * texture.coverage();
		if (above == 0) {
			return this;
		}
		float all = coverage * (1 - above) + above;
		float part = above / all;
		float rest = 1 - part;
		float plain = isTinted ? 0 : part;
		float tinted = part - plain;
		return new SideColor(rest * red + plain * texture.red(), rest * green + plain * texture.green(),
				rest * blue + plain * texture.blue(),
				rest * tintedRed + tinted * texture.red(), rest * tintedGreen + tinted * texture.green(),
				rest * tintedBlue + tinted * texture.blue(), all);
	}

	/**
	 * @param tint like in Minecraft, with red above green above blue
	 * @param shade how much light this side sends back
	 * @return red in the lowest byte, and nothing in the highest
	 */
	int color(int tint, float shade) {
		int toRed = TextureMean.number(shade * (red + tintedRed * TextureMean.light(tint >> 16 & 0xFF)));
		int toGreen = TextureMean.number(shade * (green + tintedGreen * TextureMean.light(tint >> 8 & 0xFF)));
		int toBlue = TextureMean.number(shade * (blue + tintedBlue * TextureMean.light(tint & 0xFF)));
		return toRed | toGreen << 8 | toBlue << 16;
	}

	boolean isTinted() {
		return tintedRed + tintedGreen + tintedBlue > 0;
	}
}
