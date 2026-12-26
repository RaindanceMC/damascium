package de.raindancer118.damascium.shaders;

/**
 * A texture that a pack brings along or borrows from the game.
 *
 * @param path a file of the pack like "/lib/noise.png", or an id of the game with a colon
 * @param raw null for a picture, otherwise how to read the bytes of the file
 */
public record TextureSource(String path, Raw raw) {
	/**
	 * Pixels without any header.
	 *
	 * @param target "TEXTURE_1D", "TEXTURE_2D", "TEXTURE_3D" or "TEXTURE_RECTANGLE", sizes that are not used are 1
	 */
	public record Raw(String target, TextureFormat format, int width, int height, int depth, PixelData pixels) {
		public long bytes() {
			return (long) width * height * depth * pixels.bytes();
		}
	}

	/** Whether a sampler of this type can read the texture. A pack may use one name for two textures and tell them apart by that. */
	boolean fits(String sampler) {
		String shape = raw == null ? "2D" : raw.target.equals("TEXTURE_RECTANGLE") ? "2DRect" : raw.target.substring("TEXTURE_".length());
		return sampler.endsWith("sampler" + shape);
	}

	/** Whether the texture belongs to the game. */
	public boolean fromGame() {
		return path.indexOf(':') >= 0;
	}

	/** Whether it is the light map of the game, which has no file. */
	public boolean isLightMap() {
		return path.equals("minecraft:dynamic/lightmap_1") || path.equals("minecraft:dynamic/light_map_1");
	}
}
