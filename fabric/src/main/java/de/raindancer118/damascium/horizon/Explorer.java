package de.raindancer118.damascium.horizon;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Has the world of the player make the land where nobody has been yet, from the player outwards. It is the same land that the player finds
 * there later on, since it is stored like any other.
 */
final class Explorer {
	private static final TicketType<ChunkPos> TICKET = TicketType.create("damascium_horizon", Comparator.comparingLong(ChunkPos::toLong));
	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;
	/** More at once would not be faster, but hold up the chunks around the player. */
	private static final int MOST_AT_ONCE = 32;
	/** A tick that takes longer leaves no time for this. */
	private static final long BUSY_NANOS = TimeUnit.MILLISECONDS.toNanos(35);
	/** After so many chunks it is time to look what is near now. */
	private static final int STEP = 8;

	private final ServerLevel level;
	private final ChunkBlocks.World world;
	private final int tiles;
	private final AtomicInteger onTheirWay = new AtomicInteger();
	private Rings rings;
	private ChunkPos center;

	Explorer(ServerLevel level, ChunkBlocks.World world, int reach) {
		this.level = level;
		this.world = world;
		tiles = reach / TileKey.SIDE;
	}

	/**
	 * Asks for the next chunks if there is time for them. Always on the same thread.
	 *
	 * @param listener gets every chunk, on another thread
	 * @return whether any are left
	 */
	boolean advance(ChunkPos player, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		if (center == null || center.getChessboardDistance(player) > STEP) {
			center = player;
			rings = new Rings(Math.floorDiv(player.x, CHUNKS), Math.floorDiv(player.z, CHUNKS), tiles);
		}
		while (rings != null && onTheirWay.get() < MOST_AT_ONCE && level.getServer().getAverageTickTimeNanos() < BUSY_NANOS) {
			long tile = rings.next();
			if (tile == Rings.END) {
				rings = null;
			} else if (TileKey.distance(tile, player.getMiddleBlockX(), player.getMiddleBlockZ()) < tiles * TileKey.SIDE) {
				explore(tile, isKnown, listener);
			}
		}
		return rings != null || onTheirWay.get() > 0;
	}

	private void explore(long tile, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		for (int i = 0; i < CHUNKS * CHUNKS; i++) {
			var pos = new ChunkPos(TileKey.x(tile) * CHUNKS + i % CHUNKS, TileKey.z(tile) * CHUNKS + i / CHUNKS);
			if (!isKnown.test(pos)) {
				onTheirWay.incrementAndGet();
				make(pos, listener);
			}
		}
	}

	private void make(ChunkPos pos, Consumer<ChunkBlocks> listener) {
		var server = level.getServer();
		var chunks = level.getChunkSource();
		// Whoever asks for a chunk on the thread of the server has to wait for it, others get it later
		CompletableFuture.runAsync(() -> chunks.addRegionTicket(TICKET, pos, 0, pos), server)
				.thenComposeAsync(held -> chunks.getChunkFuture(pos.x, pos.z, ChunkStatus.FULL, true), Util.backgroundExecutor())
				.whenCompleteAsync((result, failure) -> {
					take(result, listener);
					chunks.removeRegionTicket(TICKET, pos, 0, pos);
					onTheirWay.decrementAndGet();
				}, server);
	}

	/** @param result null after a failure, which Minecraft has reported already */
	private void take(ChunkResult<ChunkAccess> result, Consumer<ChunkBlocks> listener) {
		if (result != null && result.orElse(null) instanceof LevelChunk chunk) {
			listener.accept(ChunkBlocks.of(chunk, level, world));
		}
	}
}
