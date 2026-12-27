package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Tickets end when Minecraft's rules say so, theorem 31. */
class StaleTicketsTest {
	private static final int CHUNKS = 30;

	private static List<TicketType> types;
	private static ChunkMap map;

	/** What a ticket has to do: count down once per purge, and go after zero. */
	private static final class Expected {
		final TicketType type;
		final int level;
		long left;

		Expected(TicketType type, int level) {
			this.type = type;
			this.level = level;
			left = type.timeout();
		}

		boolean isLike(Ticket ticket) {
			return type == ticket.getType() && level == ticket.getTicketLevel();
		}

		@Override
		public String toString() {
			return type + " " + level;
		}
	}

	private final Map<Long, List<Expected>> expected = new TreeMap<>();
	private final TicketStorage storage = new TicketStorage();
	private final TreeSet<String> told = new TreeSet<>();

	/** Without any chunk loaded, every ticket may expire. */
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		types = List.of(TicketType.PLAYER_LOADING, TicketType.PLAYER_SIMULATION, TicketType.UNKNOWN,
				TicketType.ENDER_PEARL, TicketType.PLAYER_SPAWN, TicketType.DRAGON, TicketType.FORCED);
		map = Bare.make(ChunkMap.class);
		Bare.put(map, ChunkMap.class, "updatingChunkMap", new Long2ObjectLinkedOpenHashMap<>());
	}

	private void compare(String when) {
		for (long chunk = 0; chunk < CHUNKS; chunk++) {
			var here = storage.getTickets(chunk).stream().map(ticket -> new Expected(ticket.getType(), ticket.getTicketLevel()).toString())
					.sorted().toList();
			assertEquals(expected.getOrDefault(chunk, List.of()).stream().map(Object::toString).sorted().toList(), here, when);
		}
		assertEquals(expected.isEmpty(), !storage.hasTickets(), when);
		var forced = new TreeSet<Long>();
		expected.forEach((chunk, tickets) -> {
			if (tickets.stream().anyMatch(ticket -> ticket.type == TicketType.FORCED)) {
				forced.add(chunk);
			}
		});
		assertEquals(forced, new TreeSet<>(storage.getForceLoadedChunks()), when);
	}

	private void drop(long chunk, Predicate<Expected> isGone) {
		var tickets = expected.get(chunk);
		if (tickets != null) {
			tickets.removeIf(isGone);
			if (tickets.isEmpty()) {
				expected.remove(chunk);
			}
		}
	}

	private void purge(String when) {
		told.clear();
		storage.purgeStaleTickets(map);
		var before = new TreeSet<String>();
		for (long chunk : new ArrayList<>(expected.keySet())) {
			for (var ticket : expected.get(chunk)) {
				if (ticket.type.hasTimeout() && --ticket.left < 0) {
					if (ticket.type.doesLoad()) {
						before.add("load " + chunk);
					}
					if (ticket.type.doesSimulate()) {
						before.add("simulate " + chunk);
					}
				}
			}
			drop(chunk, ticket -> ticket.type.hasTimeout() && ticket.left < 0);
		}
		assertEquals(before, told, when);
	}

	@Test
	void theyEndInTheSameTick() {
		storage.setLoadingChunkUpdatedListener((chunk, level, isCloser) -> told.add("load " + chunk));
		storage.setSimulationChunkUpdatedListener((chunk, level, isCloser) -> told.add("simulate " + chunk));
		var random = new Random(31);
		int ended = 0;
		for (int step = 0; step < 4000; step++) {
			for (int changes = random.nextInt(4); changes > 0; changes--) {
				long chunk = random.nextInt(CHUNKS);
				var ticket = new Ticket(types.get(random.nextInt(types.size())), 30 + random.nextInt(3));
				if (random.nextBoolean()) {
					storage.addTicket(chunk, ticket);
					var here = expected.computeIfAbsent(chunk, any -> new ArrayList<>());
					var same = here.stream().filter(other -> other.isLike(ticket)).findFirst();
					if (same.isPresent()) {
						same.get().left = ticket.getType().timeout();
					} else {
						here.add(new Expected(ticket.getType(), ticket.getTicketLevel()));
					}
				} else {
					storage.removeTicket(chunk, ticket);
					drop(chunk, other -> other.isLike(ticket));
				}
			}
			purge("step " + step);
			ended += told.size();
			compare("step " + step);
			if (step % 500 == 499) {
				// Like a world that closes: everybody goes, whether they can expire or not
				var removed = new Long2ObjectOpenHashMap<List<Ticket>>();
				storage.removeTicketIf((ticket, chunk) -> ticket.getType() != TicketType.UNKNOWN, removed);
				assertTrue(removed.values().stream().flatMap(List::stream).anyMatch(ticket -> ticket.getType() == TicketType.FORCED));
				for (long chunk : new ArrayList<>(expected.keySet())) {
					drop(chunk, ticket -> ticket.type != TicketType.UNKNOWN);
				}
				compare("closed after step " + step);
			}
		}
		assertTrue(ended > 1000, "Only " + ended + " ended");
	}
}
