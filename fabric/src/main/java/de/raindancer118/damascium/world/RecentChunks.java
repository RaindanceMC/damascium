package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The chunks that somebody asked the server for in this tick. Minecraft remembers only the last four, which is too few for animals all over
 * the place. Used only by the server thread. Theorems 8 and 22 of docs/proof/world.md.
 */
public final class RecentChunks {
	private static final int SIDE = 32;

	/** Implemented by {@code ServerChunkCache}. Only for the server thread. */
	public interface Keeper {
		/**
		 * Finds a chunk without giving it a ticket.
		 *
		 * @return null unless blocks tick in the chunk. Then it has to be asked for in the usual way
		 */
		LevelChunk damascium$getTicking(long key);

		/** @return a number that changes whenever chunks may have come or gone */
		int damascium$version();

		/** @param chunk one in which blocks tick */
		void damascium$putRecent(LevelChunk chunk);
	}

	/** Null in empty slots. A chunk always has the same slot, and chunks 32 apart share it. */
	private final LevelChunk[] chunks = new LevelChunk[SIDE * SIDE];
	/** The positions that the chunks were stored under. */
	private final long[] keys = new long[SIDE * SIDE];
	/** The tick in which all of them were stored. */
	private long tick;

	private static int slot(long key) {
		return ChunkPos.getX(key) & SIDE - 1 | (ChunkPos.getZ(key) & SIDE - 1) * SIDE;
	}

	/** @return null if nobody has asked for the chunk since the tick began */
	public LevelChunk get(long key, long now) {
		int slot = slot(key);
		return now == tick && keys[slot] == key ? chunks[slot] : null;
	}

	public void put(long key, LevelChunk chunk, long now) {
		if (now != tick) {
			clear();
			tick = now;
		}
		int slot = slot(key);
		keys[slot] = key;
		chunks[slot] = chunk;
	}

	public void clear() {
		Arrays.fill(chunks, null);
	}
}
