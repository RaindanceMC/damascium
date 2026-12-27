package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Gets chunks from a world on this computer, wherever the player is. */
final class RealChunks implements Explorer.Maker {
	private static final long BUSY_NANOS = TimeUnit.MILLISECONDS.toNanos(35);
	/** Never saved, so the game need not know its name. Those who ask take it back, however long it takes. */
	private static final TicketType TICKET = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
	/** With fewer of them, threads have nothing to do while others wait for the chunks around their own. */
	private static final int MOST_AT_ONCE = 128;
	/** While the player waits for chunks, which come from the same threads, and for whoever wants the computer to stay calm. */
	private static final int FEW_AT_ONCE = 16;

	private final ServerLevel level;
	private final ChunkBlocks.World world;
	private final Backlog backlog = new Backlog();
	/** Where the player was when all chunks around were there. */
	private ChunkPos complete;

	RealChunks(ServerLevel level, ChunkBlocks.World world) {
		this.level = level;
		this.world = world;
	}

	@Override
	public boolean isOpen() {
		return level.getServer().isRunning();
	}

	@Override
	public int mostAtOnce(ChunkPos player) {
		boolean isFull = backlog.isFull(level.getServer().isPaused(), level.getChunkSource().getLoadedChunksCount());
		if (isFull || level.getServer().getAverageTickTimeNanos() > BUSY_NANOS) {
			return 0;
		}
		return mostAtOnce(Settings.get().horizonPace, isWaiting(player));
	}

	static int mostAtOnce(int pace, boolean isWaiting) {
		return pace == 0 || isWaiting ? FEW_AT_ONCE : MOST_AT_ONCE;
	}

	private boolean isWaiting(ChunkPos player) {
		if (!player.equals(complete)) {
			if (!hasAllAround(player)) {
				return true;
			}
			complete = player;
		}
		return false;
	}

	private boolean hasAllAround(ChunkPos player) {
		int distance = level.getServer().getPlayerList().getViewDistance();
		for (int x = player.x() - distance; x <= player.x() + distance; x++) {
			for (int z = player.z() - distance; z <= player.z() + distance; z++) {
				// Any thread may ask for this one, and what is missing afterwards does not take long
				if (ChunkTrackingView.isInViewDistance(player.x(), player.z(), distance, x, z)
						&& level.getChunkSource().getChunkForLighting(x, z) == null) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public void get(ChunkPos pos, Consumer<ChunkBlocks> listener, Runnable end) {
		var server = level.getServer();
		var chunks = level.getChunkSource();
		// Whoever asks for a chunk on the thread of the server has to wait for it, others get it later
		CompletableFuture.runAsync(() -> chunks.addTicketWithRadius(TICKET, pos, 0), server)
				.thenComposeAsync(held -> chunks.getChunkFuture(pos.x(), pos.z(), ChunkStatus.FULL, true), Util.backgroundExecutor())
				.whenCompleteAsync((result, failure) -> {
					take(result, listener);
					chunks.removeTicketWithRadius(TICKET, pos, 0);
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
