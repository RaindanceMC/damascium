package de.raindancer118.damascium.sending;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Set;
import net.minecraft.server.network.ServerPlayerConnection;

/** Who sees an entity. Knows without looking it up whether somebody with a seat does. See docs/proof/sending.md, theorem 5. */
public final class SeenBy extends AbstractSet<ServerPlayerConnection> {
	private final Set<ServerPlayerConnection> all;
	private long low, high;
	private int changes = ConnectionSeats.changes;

	public SeenBy(Set<ServerPlayerConnection> all) {
		this.all = all;
		mark();
	}

	@Override
	public boolean add(ServerPlayerConnection connection) {
		int seat = ConnectionSeats.of(connection);
		if (seat >= 0 && has(seat)) {
			return false;
		}
		set(seat, true);
		return all.add(connection);
	}

	@Override
	public boolean remove(Object connection) {
		int seat = ConnectionSeats.of(connection);
		if (seat >= 0 && !has(seat)) {
			return false;
		}
		set(seat, false);
		return all.remove(connection);
	}

	@Override
	public boolean contains(Object connection) {
		int seat = ConnectionSeats.of(connection);
		return seat >= 0 ? has(seat) : all.contains(connection);
	}

	@Override
	public void clear() {
		low = high = 0;
		all.clear();
	}

	@Override
	public int size() {
		return all.size();
	}

	@Override
	public boolean isEmpty() {
		return all.isEmpty();
	}

	@Override
	public Iterator<ServerPlayerConnection> iterator() {
		var each = all.iterator();
		return new Iterator<>() {
			private ServerPlayerConnection last;

			@Override
			public boolean hasNext() {
				return each.hasNext();
			}

			@Override
			public ServerPlayerConnection next() {
				return last = each.next();
			}

			@Override
			public void remove() {
				each.remove();
				set(ConnectionSeats.of(last), false);
			}
		};
	}

	private boolean has(int seat) {
		if (changes != ConnectionSeats.changes) {
			mark();
		}
		return ((seat < 64 ? low : high) >>> seat & 1) != 0;
	}

	private void set(int seat, boolean seen) {
		if (seat < 0) {
			return;
		}
		long bit = 1L << seat;
		if (seat < 64) {
			low = seen ? low | bit : low & ~bit;
		} else {
			high = seen ? high | bit : high & ~bit;
		}
	}

	private void mark() {
		changes = ConnectionSeats.changes;
		low = high = 0;
		for (var connection : all) {
			set(ConnectionSeats.of(connection), true);
		}
	}
}
