package de.raindancer118.damascium.sending;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Set;
import net.minecraft.server.network.ServerPlayerConnection;

/**
 * The connections of all players who see an entity. Beside the set of Minecraft it has one bit for each {@link ConnectionSeats seat}, so
 * adding somebody who is there already, or removing somebody who is not, needs no look into the set. That is what nearly all calls are.
 * Theorem 5 of docs/proof/sending.md.
 */
public final class SeenBy extends AbstractSet<ServerPlayerConnection> {
	private final Set<ServerPlayerConnection> connections;
	/** The bits of the seats below 64, and of those from there on. */
	private long low;
	private long high;
	/** The bits are only valid as long as this equals {@link ConnectionSeats#changes}. */
	private int knownChanges = ConnectionSeats.changes;

	/** @param connections belongs to this set from now on */
	public SeenBy(Set<ServerPlayerConnection> connections) {
		this.connections = connections;
		readSeats();
	}

	@Override
	public boolean add(ServerPlayerConnection connection) {
		int seat = ConnectionSeats.of(connection);
		if (seat >= 0 && isSet(seat)) {
			return false;
		}
		set(seat, true);
		return connections.add(connection);
	}

	@Override
	public boolean remove(Object connection) {
		int seat = ConnectionSeats.of(connection);
		if (seat >= 0 && !isSet(seat)) {
			return false;
		}
		set(seat, false);
		return connections.remove(connection);
	}

	@Override
	public boolean contains(Object connection) {
		int seat = ConnectionSeats.of(connection);
		return seat >= 0 ? isSet(seat) : connections.contains(connection);
	}

	@Override
	public void clear() {
		low = 0;
		high = 0;
		connections.clear();
	}

	@Override
	public int size() {
		return connections.size();
	}

	@Override
	public boolean isEmpty() {
		return connections.isEmpty();
	}

	@Override
	public Iterator<ServerPlayerConnection> iterator() {
		var iterator = connections.iterator();
		return new Iterator<>() {
			private ServerPlayerConnection last;

			@Override
			public boolean hasNext() {
				return iterator.hasNext();
			}

			@Override
			public ServerPlayerConnection next() {
				last = iterator.next();
				return last;
			}

			@Override
			public void remove() {
				iterator.remove();
				set(ConnectionSeats.of(last), false);
			}
		};
	}

	private boolean isSet(int seat) {
		if (knownChanges != ConnectionSeats.changes) {
			readSeats();
		}
		return ((seat < Long.SIZE ? low : high) >>> seat & 1) != 0;
	}

	/** Does nothing for a connection without a seat. */
	private void set(int seat, boolean isSeen) {
		if (seat < 0) {
			return;
		}
		long bit = 1L << seat;
		if (seat < Long.SIZE) {
			low = isSeen ? low | bit : low & ~bit;
		} else {
			high = isSeen ? high | bit : high & ~bit;
		}
	}

	private void readSeats() {
		knownChanges = ConnectionSeats.changes;
		low = 0;
		high = 0;
		for (var connection : connections) {
			set(ConnectionSeats.of(connection), true);
		}
	}
}
