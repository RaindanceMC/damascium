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

/** The tickets for the chunks around players, which Minecraft hands out one after the other. See docs/proof/world.md, theorem 29. */
public final class PlayerTickets implements PlayerReach.Turn {
	private final DistanceManager manager;
	private final PlayerReach reach = new PlayerReach();
	private DistanceQueue<?> rings;
	private int viewDistance;
	/** For the thread of the queue. */
	private volatile PlayerReach.Squares squares = new PlayerReach.Squares();
	/** False while the queue will be sorted anyway. */
	private final AtomicBoolean isSorted = new AtomicBoolean(true);

	/** @param manager whose queue nobody has used yet */
	public PlayerTickets(DistanceManager manager) {
		this.manager = manager;
		manager.ticketThrottler.queues.replaceAll((processor, queue) -> {
			var more = new DistanceQueue<Function<ProcessorHandle<Unit>, ?>>(processor.name() + "_queue", queue.maxTasks);
			rings = more;
			return more;
		});
	}

	/** Somebody has come here or gone from here, or sees another distance. */
	public void touch(long place) {
		reach.touch(place);
	}

	public void setViewDistance(int viewDistance) {
		this.viewDistance = viewDistance;
		reach.touchAll();
	}

	public void update() {
		reach.update(this::reach, this);
	}

	/** Up to where Minecraft goes, everybody gets what the server allows, whatever they ask for. Further out, only who sees it gets it. */
	private int reach(long place) {
		var players = manager.playersPerChunk.get(place);
		int most = PlayerReach.NOBODY;
		if (players != null) {
			for (var player : players) {
				most = Math.max(most,
						Mth.clamp(player.requestedViewDistance(), Math.min(PlayerReach.MINECRAFTS, viewDistance), viewDistance));
			}
		}
		return most;
	}

	/** The queue asks how far away the chunk is when it gets there, which may be later. */
	@Override
	public void enter(long chunk) {
		manager.ticketThrottlerInput.tell(ChunkTaskPriorityQueueSorter.message(() -> manager.mainThreadExecutor.execute(() -> {
			if (reach.contains(chunk)) {
				manager.addTicket(chunk, ticket(chunk));
				manager.ticketsToRelease.add(chunk);
			} else {
				manager.ticketThrottlerReleaser.tell(ChunkTaskPriorityQueueSorter.release(() -> {
				}, chunk, false));
			}
		}), chunk, () -> Math.max(0, squares.level(chunk))));
	}

	@Override
	public void leave(long chunk) {
		manager.ticketThrottlerReleaser.tell(ChunkTaskPriorityQueueSorter
				.release(() -> manager.mainThreadExecutor.execute(() -> manager.removeTicket(chunk, ticket(chunk))), chunk, true));
	}

	@Override
	public void moved(PlayerReach.Squares squares) {
		this.squares = squares;
		if (isSorted.getAndSet(false)) {
			manager.ticketThrottler.mailbox.tell(new StrictQueue.IntRunnable(2, () -> {
				isSorted.set(true);
				rings.sort(this.squares);
			}));
		}
	}

	private static Ticket<ChunkPos> ticket(long chunk) {
		return new Ticket<>(TicketType.PLAYER, DistanceManager.PLAYER_TICKET_LEVEL, new ChunkPos(chunk));
	}
}
