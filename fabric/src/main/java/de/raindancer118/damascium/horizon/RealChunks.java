package de.raindancer118.damascium.horizon;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Gets chunks from a world on this computer, wherever the player is. */
record RealChunks(ServerLevel level, ChunkBlocks.World world) implements Explorer.Maker {
	private static final long BUSY_NANOS = TimeUnit.MILLISECONDS.toNanos(35);
	private static final TicketType<ChunkPos> TICKET = TicketType.create("damascium_horizon", Comparator.comparingLong(ChunkPos::toLong));

	@Override
	public boolean isOpen() {
		return level.getServer().isRunning();
	}

	@Override
	public boolean isBusy() {
		return level.getServer().getAverageTickTimeNanos() > BUSY_NANOS;
	}

	@Override
	public void get(ChunkPos pos, Consumer<ChunkBlocks> listener, Runnable end) {
		var server = level.getServer();
		var chunks = level.getChunkSource();
		// Whoever asks for a chunk on the thread of the server has to wait for it, others get it later
		CompletableFuture.runAsync(() -> chunks.addRegionTicket(TICKET, pos, 0, pos), server)
				.thenComposeAsync(held -> chunks.getChunkFuture(pos.x, pos.z, ChunkStatus.FULL, true), Util.backgroundExecutor())
				.whenCompleteAsync((result, failure) -> {
					take(result, listener);
					chunks.removeRegionTicket(TICKET, pos, 0, pos);
					end.run();
				}, server);
	}

	/** @param result null after a failure, which Minecraft has reported already */
	private void take(ChunkResult<ChunkAccess> result, Consumer<ChunkBlocks> listener) {
		if (result != null && result.orElse(null) instanceof LevelChunk chunk) {
			listener.accept(ChunkBlocks.of(chunk, level, world));
		}
	}
}
