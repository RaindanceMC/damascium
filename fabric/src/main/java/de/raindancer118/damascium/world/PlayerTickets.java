package de.raindancer118.damascium.world;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.util.thread.ProcessorHandle;
import net.minecraft.util.thread.StrictQueue;
import net.minecraft.world.level.ChunkPos;

/**
 * Hands out the tickets that keep the chunks around players loaded. Takes the place of Minecraft's {@code PlayerTicketTracker}: it finds
 * the
 * chunks with {@link PlayerReach} and passes them through a {@link DistanceQueue}, the nearest ones first. Theorem 29 of
 * docs/proof/world.md.
 */
public final class PlayerTickets implements PlayerReach.Listener {
	private final DistanceManager manager;
	private final PlayerReach reach = new PlayerReach();
	private DistanceQueue<?> queue;
	private int viewDistance;
	/** What the thread of the queue computes distances from. */
	private volatile PlayerReach.Squares squares = new PlayerReach.Squares();
	/** False while a task that sorts the queue is on its way. */
	private final AtomicBoolean isSorted = new AtomicBoolean(true);

	/** @param manager whose queue has not been used yet */
	public PlayerTickets(DistanceManager manager) {
		this.manager = manager;
		manager.ticketThrottler.queues.replaceAll((processor, old) -> {
			var larger = new DistanceQueue<Function<ProcessorHandle<Unit>, ?>>(processor.name() + "_queue", old.maxTasks);
			queue = larger;
			return larger;
		});
	}

	/** @param place a chunk with other players in it than before, or with players that see another distance now */
	public void markChanged(long place) {
		reach.markChanged(place);
	}

	public void setViewDistance(int viewDistance) {
		this.viewDistance = viewDistance;
		reach.markAllChanged();
	}

	public void update() {
		reach.update(this::reachAt, this);
	}

	/**
	 * Up to {@link PlayerReach#VANILLA_MAX_DISTANCE} all players get what the server allows, whatever they ask for, as in Minecraft. Beyond
	 * that, only those who want to see that far get it.
	 */
	private int reachAt(long place) {
		var players = manager.playersPerChunk.get(place);
		int farthest = PlayerReach.NOBODY;
		if (players != null) {
			int least = Math.min(PlayerReach.VANILLA_MAX_DISTANCE, viewDistance);
			for (var player : players) {
				farthest = Math.max(farthest, Mth.clamp(player.requestedViewDistance(), least, viewDistance));
			}
		}
		return farthest;
	}

	/** Queues the chunk for its ticket. The queue asks for the distance when it gets there, which may be later than this. */
	@Override
	public void chunkEntered(long chunk) {
		Runnable giveTicket = () -> {
			if (reach.contains(chunk)) {
				manager.addTicket(chunk, ticket(chunk));
				manager.ticketsToRelease.add(chunk);
			} else {
				manager.ticketThrottlerReleaser.tell(ChunkTaskPriorityQueueSorter.release(() -> {
				}, chunk, false));
			}
		};
		manager.ticketThrottlerInput.tell(ChunkTaskPriorityQueueSorter.message(() -> manager.mainThreadExecutor.execute(giveTicket), chunk,
				() -> Math.max(0, squares.distance(chunk))));
	}

	@Override
	public void chunkLeft(long chunk) {
		manager.ticketThrottlerReleaser.tell(ChunkTaskPriorityQueueSorter
				.release(() -> manager.mainThreadExecutor.execute(() -> manager.removeTicket(chunk, ticket(chunk))), chunk, true));
	}

	@Override
	public void squaresChanged(PlayerReach.Squares squares) {
		this.squares = squares;
		if (isSorted.getAndSet(false)) {
			manager.ticketThrottler.mailbox.tell(new StrictQueue.IntRunnable(2, () -> {
				isSorted.set(true);
				queue.updateLevels(this.squares);
			}));
		}
	}

	private static Ticket<ChunkPos> ticket(long chunk) {
		return new Ticket<>(TicketType.PLAYER, DistanceManager.PLAYER_TICKET_LEVEL, new ChunkPos(chunk));
	}
}
