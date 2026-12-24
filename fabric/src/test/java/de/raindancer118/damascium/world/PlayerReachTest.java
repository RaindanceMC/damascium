package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.management.ThreadMXBean;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.util.thread.ProcessorHandle;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import sun.misc.Unsafe;

class PlayerReachTest {
	private static Unsafe unsafe;
	private static Field requested;

	/** Collects what it shall do, except for what a constructor waits for. */
	private static final class Later implements Executor {
		final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
		boolean isMade;

		@Override
		public void execute(Runnable task) {
			if (isMade) {
				tasks.add(task);
			} else {
				task.run();
			}
		}

		boolean run() {
			var task = tasks.poll();
			if (task != null) {
				task.run();
			}
			return task != null;
		}
	}

	/** Hands out tickets like Minecraft does, or like {@link PlayerTickets}. */
	private static final class Side extends DistanceManager {
		final Later background, main;
		final PlayerTicketTracker theirs;
		final PlayerTickets ours;

		Side(boolean isMinecrafts) {
			this(new Later(), new Later(), isMinecrafts);
		}

		private Side(Later background, Later main, boolean isMinecrafts) {
			super(background, main);
			this.background = background;
			this.main = main;
			background.isMade = true;
			main.isMade = true;
			theirs = isMinecrafts ? new PlayerTicketTracker(PlayerReach.VANILLA_MAX_DISTANCE) : null;
			ours = isMinecrafts ? null : new PlayerTickets(this);
			if (isMinecrafts) {
				ticketThrottler.queues.replaceAll(
						(processor, queue) -> new ChunkTaskPriorityQueue<Function<ProcessorHandle<Unit>, ?>>("theirs", queue.maxTasks));
			}
		}

		void come(long place, ServerPlayer player) {
			playersPerChunk.computeIfAbsent(place, any -> new ObjectOpenHashSet<>()).add(player);
			if (theirs != null) {
				theirs.update(place, 0, true);
			} else {
				ours.markChanged(place);
			}
		}

		void go(long place, ServerPlayer player) {
			var here = playersPerChunk.get(place);
			here.remove(player);
			if (here.isEmpty()) {
				playersPerChunk.remove(place);
				if (theirs != null) {
					theirs.update(place, Integer.MAX_VALUE, false);
				}
			}
			if (ours != null) {
				ours.markChanged(place);
			}
		}

		void setViewDistance(int viewDistance) {
			if (theirs != null) {
				theirs.updateViewDistance(viewDistance);
			} else {
				ours.setViewDistance(viewDistance);
			}
		}

		void update() {
			if (theirs != null) {
				theirs.runAllUpdates();
			} else {
				ours.update();
			}
		}

		/** Only the queue is brought up to date. The game does nothing. */
		void sort() {
			while (background.run()) {
			}
		}

		/** The game does everything, and every chunk is there as soon as it has a ticket. */
		void finish() {
			do {
				while (background.run() | main.run()) {
				}
				for (long chunk : ticketsToRelease.toLongArray()) {
					ticketThrottlerReleaser.tell(ChunkTaskPriorityQueueSorter.release(() -> {
					}, chunk, false));
				}
				ticketsToRelease.clear();
			} while (!background.tasks.isEmpty() || !main.tasks.isEmpty());
		}

		TreeSet<Long> withTicket() {
			return new TreeSet<>(tickets.keySet());
		}

		/** @return for each chunk that waits how far away it is */
		TreeMap<Long, Integer> waiting(Iterable<Long> chunks) {
			var levels = new TreeMap<Long, Integer>();
			for (var queue : ticketThrottler.queues.values()) {
				if (queue instanceof DistanceQueue<?> rings) {
					chunks.forEach(chunk -> {
						if (rings.levelOf(chunk) >= 0) {
							levels.put(chunk, rings.levelOf(chunk));
						}
					});
				} else {
					for (int level = 0; level < queue.taskQueue.size(); level++) {
						for (long chunk : queue.taskQueue.get(level).keySet()) {
							assertEquals(null, levels.put(chunk, level));
						}
					}
				}
			}
			return levels;
		}

		@Override
		protected boolean isChunkToRemove(long chunk) {
			return false;
		}

		@Override
		protected ChunkHolder getChunk(long chunk) {
			return null;
		}

		@Override
		protected ChunkHolder updateChunkScheduling(long chunk, int level, ChunkHolder holder, int before) {
			return null;
		}
	}

	@BeforeAll
	static void start() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		unsafe = (Unsafe) field.get(null);
		for (var candidate : ServerPlayer.class.getDeclaredFields()) {
			if (candidate.getName().equals("requestedViewDistance")) {
				requested = candidate;
			}
		}
		requested.setAccessible(true);
	}

	/** A player without a world. It can only say who it is and how far it sees. */
	private static ServerPlayer player(int id, int distance) {
		try {
			var player = (ServerPlayer) unsafe.allocateInstance(ServerPlayer.class);
			player.setId(id);
			requested.setInt(player, distance);
			return player;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static long near(Random random, long place, int steps) {
		return ChunkPos.asLong(ChunkPos.getX(place) + random.nextInt(2 * steps + 1) - steps,
				ChunkPos.getZ(place) + random.nextInt(2 * steps + 1) - steps);
	}

	private static TreeSet<Long> all(Map<ServerPlayer, Long> places, int distance) {
		var all = new TreeSet<Long>();
		for (long place : places.values()) {
			for (int x = -distance; x <= distance; x++) {
				for (int z = -distance; z <= distance; z++) {
					all.add(ChunkPos.asLong(ChunkPos.getX(place) + x, ChunkPos.getZ(place) + z));
				}
			}
		}
		return all;
	}

	/** Players come, fly, jump far away, stand on the same chunk and leave, and the distance changes in between. */
	@Test
	void handsOutTheSameTicketsAsMinecraft() {
		for (int seed = 0; seed < 12; seed++) {
			var random = new Random(seed);
			var sides = List.of(new Side(true), new Side(false));
			var places = new LinkedHashMap<ServerPlayer, Long>();
			int distance = 2 + random.nextInt(9);
			for (var side : sides) {
				side.setViewDistance(distance);
			}
			for (int step = 0; step < 250; step++) {
				for (int changes = random.nextInt(3); changes >= 0; changes--) {
					int what = random.nextInt(20);
					var players = new ArrayList<>(places.keySet());
					if (players.isEmpty() || what == 0 && players.size() < 6) {
						var player = player(1000 * step + changes, 0);
						long place = players.isEmpty() ? 0 : near(random, places.get(players.getFirst()), 12);
						places.put(player, place);
						sides.forEach(side -> side.come(place, player));
					} else if (what == 1) {
						var player = players.get(random.nextInt(players.size()));
						long place = places.remove(player);
						sides.forEach(side -> side.go(place, player));
					} else if (what == 2) {
						distance = 2 + random.nextInt(step % 50 == 0 ? 31 : 12);
						for (var side : sides) {
							side.setViewDistance(distance);
						}
					} else {
						var player = players.get(random.nextInt(players.size()));
						long from = places.get(player);
						long to = near(random, from, what == 3 ? 100 : what < 8 ? 3 : 1);
						places.put(player, to);
						for (var side : sides) {
							side.go(from, player);
							side.come(to, player);
						}
					}
				}
				sides.forEach(Side::update);
				// Minecraft forgets chunks if its queue has not heard of the last change yet
				sides.getFirst().sort();
				if (random.nextInt(3) == 0) {
					sides.forEach(Side::finish);
					var expected = all(places, distance);
					assertEquals(expected, sides.get(0).withTicket(), "Minecraft, seed " + seed + " step " + step);
					assertEquals(expected, sides.get(1).withTicket(), "seed " + seed + " step " + step);
					sides.forEach(side -> assertEquals(Map.of(), side.waiting(expected)));
				}
			}
		}
	}

	/**
	 * Nobody works off the queue, so everything that has entered still waits. The four that are already on their way are others on each
	 * side.
	 */
	@Test
	void whoWaitsIsAsFarAwayAsInMinecraft() {
		for (int seed = 0; seed < 12; seed++) {
			var random = new Random(seed);
			var sides = List.of(new Side(true), new Side(false));
			for (var side : sides) {
				side.ticketThrottler.queues.values().forEach(queue -> {
					for (int i = 0; i < 4; i++) {
						queue.acquired.add(ChunkPos.asLong(100000, i));
					}
				});
				side.setViewDistance(8);
			}
			var places = new LinkedHashMap<ServerPlayer, Long>();
			for (int i = 0; i < 4; i++) {
				var player = player(i, 0);
				long place = near(random, 0, 10);
				places.put(player, place);
				sides.forEach(side -> side.come(place, player));
			}
			for (int step = 0; step < 60; step++) {
				places.replaceAll((player, from) -> {
					long to = near(random, from, 1);
					sides.forEach(side -> {
						side.go(from, player);
						side.come(to, player);
					});
					return to;
				});
				sides.forEach(Side::update);
				sides.forEach(Side::sort);
				var all = all(places, 8);
				var expected = sides.get(0).waiting(all);
				assertEquals(all, expected.navigableKeySet());
				assertEquals(expected, sides.get(1).waiting(all), "seed " + seed + " step " + step);
			}
		}
	}

	/** Behind the distance where Minecraft stops, nobody gets more than they see. */
	@Test
	void onlyWhoSeesFurtherGetsMore() {
		var side = new Side(false);
		side.setViewDistance(128);
		var near = player(1, 10);
		var far = player(2, 127);
		long there = ChunkPos.asLong(1000, 0);
		side.come(0, near);
		side.come(there, far);
		side.update();
		side.finish();
		assertEquals(65 * 65 + 255 * 255, side.withTicket().size());
		side.come(0, far);
		side.go(there, far);
		side.update();
		side.finish();
		assertEquals(255 * 255, side.withTicket().size());
		side.go(0, far);
		side.update();
		side.finish();
		assertEquals(65 * 65, side.withTicket().size());
		side.setViewDistance(5);
		side.update();
		side.finish();
		assertEquals(11 * 11, side.withTicket().size());
		side.go(0, near);
		side.update();
		side.finish();
		assertEquals(0, side.withTicket().size());
	}

	/** What it costs to cross the border of a chunk, with everything loaded and with everything still on its way: -Dreach.time=true. */
	@Test
	@EnabledIfSystemProperty(named = "reach.time", matches = "true")
	void measure() {
		var bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		for (int run = 0; run < 3; run++) {
			for (boolean isLoaded : new boolean[] {true, false}) {
				for (int distance : new int[] {10, 32, 64, 128}) {
					for (boolean isMinecrafts : new boolean[] {true, false}) {
						if (isMinecrafts && distance > PlayerReach.VANILLA_MAX_DISTANCE) {
							continue;
						}
						var side = new Side(isMinecrafts);
						if (!isLoaded) {
							side.ticketThrottler.queues.values().forEach(queue -> {
								for (int i = 0; i < 4; i++) {
									queue.acquired.add(ChunkPos.asLong(100000, i));
								}
							});
						}
						side.setViewDistance(distance);
						var player = player(1, distance);
						side.come(0, player);
						int steps = distance > 64 ? 60 : 200;
						long here = 0;
						long behind = 0;
						long bytes = 0;
						for (int x = 1; x <= steps; x++) {
							side.update();
							if (isLoaded) {
								side.finish();
							} else {
								side.sort();
							}
							long before = bean.getCurrentThreadAllocatedBytes();
							long start = System.nanoTime();
							side.go(ChunkPos.asLong(x - 1, 0), player);
							side.come(ChunkPos.asLong(x, 0), player);
							side.update();
							long middle = System.nanoTime();
							side.sort();
							if (x > steps / 2) {
								here += middle - start;
								behind += System.nanoTime() - middle;
								bytes += bean.getCurrentThreadAllocatedBytes() - before;
							}
						}
						int count = steps - steps / 2;
						System.out.printf(Locale.ROOT, "REACH %-6s %-9s %3d chunks: %8.1f us in the tick, %8.1f us in the queue, %7d KB%n",
								isLoaded ? "loaded" : "waits", isMinecrafts ? "minecraft" : "damascium", distance, here / 1e3 / count,
								behind / 1e3 / count, bytes / 1024 / count);
					}
				}
			}
			for (int distance : new int[] {10, 32, 64, 128}) {
				var from = new ChunkTrackingView.Positioned(new ChunkPos(0, 0), distance);
				var to = new ChunkTrackingView.Positioned(new ChunkPos(1, 0), distance);
				var count = new int[1];
				var times = new long[2];
				for (int i = 0; i < 2000; i++) {
					long start = System.nanoTime();
					ChunkTrackingView.difference(from, to, chunk -> count[0]++, chunk -> count[0]++);
					long middle = System.nanoTime();
					ViewEdges.difference(from, to, chunk -> count[0]++, chunk -> count[0]++);
					times[0] += i < 1000 ? 0 : middle - start;
					times[1] += i < 1000 ? 0 : System.nanoTime() - middle;
				}
				System.out.printf(Locale.ROOT, "REACH view of %3d chunks: minecraft %7.1f us, damascium %7.1f us (%d)%n", distance,
						times[0] / 1e6, times[1] / 1e6, count[0]);
			}
		}
	}
}
