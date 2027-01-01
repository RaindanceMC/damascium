package de.raindancer118.damascium.horizon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/**
 * The light in chunks that Paper has stored. It says of each that it has none, so that Minecraft would make it anew, and keeps the truth
 * in numbers of its own.
 */
final class Starlight {
	/** Of the light in a chunk. Paper makes that of any other anew. */
	private static final int VERSION = 11;
	/** All of it is dark, and no bytes are stored for that. Without a state, a section is as light as the one above. */
	private static final int DARK = 1;
	/** Paper knows it, but no player gets it. */
	private static final int HIDDEN = 3;
	private static final int BYTES = 2048;

	private Starlight() {}

	/** @return the same chunk, changed to what Minecraft would have stored */
	static CompoundTag asMinecraft(CompoundTag chunk) {
		if (chunk.getIntOr("starlight.light_version", 0) != VERSION) {
			return chunk;
		}
		chunk.putBoolean(SerializableChunkData.IS_LIGHT_ON_TAG, true);
		chunk.getListOrEmpty(SerializableChunkData.SECTIONS_TAG).compoundStream().forEach(section -> {
			change(section, "starlight.skylight_state", SerializableChunkData.SKY_LIGHT_TAG);
			change(section, "starlight.blocklight_state", SerializableChunkData.BLOCK_LIGHT_TAG);
		});
		return chunk;
	}

	private static void change(CompoundTag section, String state, String light) {
		switch (section.getIntOr(state, 0)) {
			case DARK -> section.putByteArray(light, new byte[BYTES]);
			case HIDDEN -> section.remove(light);
			default -> {}
		}
	}
}
