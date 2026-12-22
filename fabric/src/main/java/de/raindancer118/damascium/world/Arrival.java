package de.raindancer118.damascium.world;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * A chunk from the server, unpacked by the thread that received it, before the render thread gets to know about the packet.
 * Nothing overtakes anything: see docs/proof/world.md, theorem 2.
 */
public final class Arrival {
	/** The data of the packet carries what was made of it. */
	public interface Holder {
		LevelChunk damascium$takeArrival();

		void damascium$arrived(LevelChunk chunk);
	}

	/** A chunk whose blocks, biomes and light sources are there already. */
	public interface Unpacked {
		boolean damascium$isUnpacked();

		void damascium$unpacked(boolean unpacked);
	}

	/** What the packet the render thread is working on brought along. */
	private static LevelChunk current;

	private Arrival() {
	}

	/** On the thread of the network. The level may be the one before, if the render thread is behind. {@link #take} finds out. */
	public static void unpack(ClientboundLevelChunkWithLightPacket packet, ClientLevel level) {
		try {
			var data = packet.getChunkData();
			var chunk = new LevelChunk(level, new ChunkPos(packet.getX(), packet.getZ()));
			var buffer = data.getReadBuffer();
			for (var section : chunk.getSections()) {
				section.read(buffer);
			}
			chunk.initializeLightSources();
			((Unpacked) chunk).damascium$unpacked(true);
			((Holder) data).damascium$arrived(chunk);
		} catch (RuntimeException broken) {
			// The render thread reads it again and complains the way it always does
		}
	}

	public static void begin(Object data) {
		current = ((Holder) data).damascium$takeArrival();
	}

	public static void end() {
		current = null;
	}

	/** @return the chunk if it is the right one, or null */
	public static LevelChunk take(Level level, ChunkPos pos) {
		var chunk = current;
		current = null;
		return chunk != null && chunk.getLevel() == level && chunk.getPos().equals(pos) ? chunk : null;
	}
}
