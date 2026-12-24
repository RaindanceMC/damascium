package de.raindancer118.damascium.horizon;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.level.ChunkPos;

/** Chunks that somebody has stored already. Only for one thread. */
interface Supply extends AutoCloseable {
	/** What has been read of a chunk. */
	record Found(ChunkPos pos, ChunkScan.Blocks blocks) {}

	/** One that can be read on any thread. */
	interface Chunk {
		/** @return empty if it is not finished, or if nobody has it after all */
		Optional<Found> read();
	}

	/** @return whether there is nothing left to find, or nobody left to ask */
	boolean isDone();

	/**
	 * @param player what is near comes first
	 * @return the next ones that nobody knows yet
	 */
	List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown);

	/** Everything it has found up to now is safe, nobody needs to find it again. All chunks have been read. */
	default void stored() {}

	@Override
	default void close() {}
}
