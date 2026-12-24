package de.raindancer118.damascium.world;

import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Unpacks a chunk from the server on the thread that received it, so that the render thread does not have to. The finished chunk travels
 * with the packet, therefore nothing can overtake anything. Theorem 2 of docs/proof/world.md.
 */
public final class UnpackedChunk {
	/** Implemented by {@code ClientboundLevelChunkPacketData}. */
	public interface Holder {
		/** @return the chunk, only once, or null */
		LevelChunk damascium$takeUnpacked();

		void damascium$setUnpacked(LevelChunk chunk);
	}

	/** Implemented by {@code LevelChunk}. */
	public interface Unpacked {
		/** @return true if blocks, biomes and light sources are there already, so that the packet does not have to be read again */
		boolean damascium$isUnpacked();

		void damascium$setUnpacked(boolean isUnpacked);
	}

	/** The chunk of the packet that the render thread is working on. Only for that thread. */
	private static LevelChunk current;

	private UnpackedChunk() {}

	/**
	 * Runs on the network thread.
	 *
	 * @param level may be the one before, if the render thread is behind. {@link #take} finds out
	 */
	public static void unpack(ClientboundLevelChunkPacketData data, Level level, ChunkPos pos) {
		try {
			var chunk = new LevelChunk(level, pos);
			var buffer = data.getReadBuffer();
			for (var section : chunk.getSections()) {
				section.read(buffer);
			}
			chunk.initializeLightSources();
			((Unpacked) chunk).damascium$setUnpacked(true);
			((Holder) data).damascium$setUnpacked(chunk);
		} catch (RuntimeException broken) {
			// The render thread reads the packet again and reports the error the way it always does
		}
	}

	/** The render thread begins to handle this packet. */
	public static void begin(Object data) {
		current = ((Holder) data).damascium$takeUnpacked();
	}

	public static void end() {
		current = null;
	}

	/** @return the chunk of the current packet if it belongs to this place, otherwise null */
	public static LevelChunk take(Level level, ChunkPos pos) {
		var chunk = current;
		current = null;
		return chunk != null && chunk.getLevel() == level && chunk.getPos().equals(pos) ? chunk : null;
	}
}
