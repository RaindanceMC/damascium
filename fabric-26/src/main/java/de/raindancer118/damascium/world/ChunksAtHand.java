package de.raindancer118.damascium.world;

import net.minecraft.world.level.chunk.LevelChunk;

/** Implemented by {@code ServerChunkCache}. Only for the server thread. Theorem 22 of docs/proof/world.md. */
public interface ChunksAtHand {
	/**
	 * Finds a chunk without giving it a ticket.
	 *
	 * @return null unless blocks tick in the chunk. Then it has to be asked for in the usual way
	 */
	LevelChunk damascium$getTicking(long key);
}
