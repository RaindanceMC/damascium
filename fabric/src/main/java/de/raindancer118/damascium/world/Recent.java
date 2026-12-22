package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The chunks somebody asked the server for in this tick. Minecraft remembers the last four, which is too few for animals all over
 * the place. See docs/proof/world.md, theorem 8.
 */
public final class Recent {
	private static final int SIDE = 16;

	private final LevelChunk[] chunks = new LevelChunk[SIDE * SIDE];
	private final long[] names = new long[SIDE * SIDE];
	private long tick;

	private static int place(long name) {
		return ChunkPos.getX(name) & SIDE - 1 | (ChunkPos.getZ(name) & SIDE - 1) * SIDE;
	}

	/** @return null if nobody has asked for it since the tick began */
	public LevelChunk get(long name, long now) {
		int place = place(name);
		return now == tick && names[place] == name ? chunks[place] : null;
	}

	public void put(long name, LevelChunk chunk, long now) {
		if (now != tick) {
			forget();
			tick = now;
		}
		int place = place(name);
		names[place] = name;
		chunks[place] = chunk;
	}

	public void forget() {
		Arrays.fill(chunks, null);
	}
}
