package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SeenByTest {
	/** Everybody who came, as the seats are the same for all tests. */
	private static final List<Guest> CAME = new ArrayList<>();

	@AfterEach
	void everybodyLeaves() {
		CAME.forEach(guest -> guest.gone = true);
		CAME.clear();
	}

	/** All of them are equal, as only the same one counts. */
	private static class Stranger implements ServerPlayerConnection {
		@Override
		public ServerPlayer getPlayer() {
			return null;
		}

		@Override
		public void send(Packet<?> packet) {}

		@Override
		public boolean equals(Object other) {
			return other instanceof Stranger;
		}

		@Override
		public int hashCode() {
			return 1;
		}
	}

	private static final class Guest extends Stranger implements ConnectionSeats.Seated {
		private int seat = ConnectionSeats.UNASSIGNED;
		private boolean gone;

		private Guest() {
			CAME.add(this);
		}

		@Override
		public int damascium$seat() {
			return seat;
		}

		@Override
		public void damascium$setSeat(int seat) {
			this.seat = seat;
		}

		@Override
		public boolean damascium$isGone() {
			return gone;
		}
	}

	private static Set<ServerPlayerConnection> minecrafts() {
		return Collections.newSetFromMap(new IdentityHashMap<>());
	}

	/** More players than seats, who come and go, and entities that nobody asks for a long time. */
	@Test
	void answersLikeTheSetOfMinecraft() {
		var random = new Random(5);
		var guests = new ArrayList<ServerPlayerConnection>();
		var sets = new ArrayList<Set<ServerPlayerConnection>>();
		var references = new ArrayList<Set<ServerPlayerConnection>>();
		for (int i = 0; i < 40; i++) {
			sets.add(new SeenBy(minecrafts()));
			references.add(minecrafts());
		}
		int withoutSeat = 0, mostSeats = 0;
		for (int step = 0; step < 400_000; step++) {
			if (guests.size() < 20 + step / 2000 && random.nextInt(20) == 0) {
				guests.add(random.nextInt(30) == 0 ? new Stranger() : new Guest());
			}
			if (guests.isEmpty()) {
				continue;
			}
			int which = random.nextInt(step % 5000 < 2500 ? 5 : sets.size());
			var set = sets.get(which);
			var reference = references.get(which);
			var guest = guests.get(random.nextInt(guests.size()));
			switch (random.nextInt(12)) {
				case 0, 1, 2, 3 -> assertEquals(reference.add(guest), set.add(guest));
				case 4, 5, 6, 7 -> assertEquals(reference.remove(guest), set.remove(guest));
				case 8 -> assertEquals(reference.contains(guest), set.contains(guest));
				case 9 -> {
					if (random.nextInt(100) == 0) {
						reference.clear();
						set.clear();
					}
				}
				case 10 -> {
					for (var each = set.iterator(); each.hasNext();) {
						var one = each.next();
						if (random.nextInt(20) == 0) {
							each.remove();
							assertTrue(reference.remove(one));
						}
					}
				}
				default -> {
					// Somebody leaves. Minecraft takes them out of what they saw, now or a while later
					if (random.nextInt(40) == 0) {
						guests.removeIf(one -> one == guest);
						if (guest instanceof Guest known) {
							known.gone = true;
						}
						for (int i = 0; i < sets.size(); i++) {
							if (random.nextInt(3) > 0) {
								assertEquals(references.get(i).remove(guest), sets.get(i).remove(guest));
							}
						}
					}
				}
			}
			assertEquals(reference.size(), set.size());
			assertEquals(reference.isEmpty(), set.isEmpty());
			if (step % 50 == 0) {
				var same = minecrafts();
				same.addAll(set);
				assertEquals(reference.size(), same.size());
				assertTrue(same.stream().allMatch(reference::contains));
				int none = 0;
				for (var each : guests) {
					none += each instanceof Guest known && known.seat == ConnectionSeats.NONE ? 1 : 0;
				}
				withoutSeat = Math.max(withoutSeat, none);
				mostSeats = Math.max(mostSeats, guests.size() - none);
			}
		}
		assertTrue(withoutSeat > 0 && mostSeats > 64, withoutSeat + " without a seat, " + mostSeats + " with one");
	}

	@Test
	void takesNobodyForSomebodyElseInTheSameSeat() {
		var first = new Guest();
		var set = new SeenBy(minecrafts());
		set.add(first);
		first.gone = true;
		var others = new ArrayList<Guest>();
		// More than there are seats, so that somebody gets the one of the first
		for (int i = 0; i < 2 * ConnectionSeats.COUNT; i++) {
			var other = new Guest();
			others.add(other);
			assertTrue(!set.contains(other) && !set.remove(other));
		}
		assertTrue(others.stream().anyMatch(other -> other.seat >= 0));
		assertEquals(ConnectionSeats.NONE, first.seat);
		assertEquals(List.of(first), List.copyOf(set));
		assertTrue(set.remove(first));
	}
}
