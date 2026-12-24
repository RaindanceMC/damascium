package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;

/**
 * Finds the nearest player for many positions in a row, as long as nobody moves. Minecraft asks every player again for each of up to twelve
 * positions, here their coordinates are only collected once. Theorem 24 of docs/proof/world.md.
 */
public final class NearestPlayers<E extends Entity> {
	private final List<E> players = new ArrayList<>();
	/** Three coordinates for each player. */
	private double[] positions = new double[3 * 8];
	private boolean isStale = true;

	/** Has to be called as soon as somebody may have moved, come or gone. */
	public void invalidate() {
		isStale = true;
		players.clear();
	}

	/**
	 * @param filter which of the candidates count
	 * @return the nearest one, and the first of several equally near ones, or null if there is nobody
	 */
	public E find(Iterable<? extends E> candidates, Predicate<? super E> filter, double x, double y, double z) {
		if (isStale) {
			collect(candidates, filter);
		}
		double leastDistance = -1.0;
		int nearest = -1;
		for (int i = 0; i < players.size(); i++) {
			double toX = positions[3 * i] - x;
			double toY = positions[3 * i + 1] - y;
			double toZ = positions[3 * i + 2] - z;
			double distance = toX * toX + toY * toY + toZ * toZ;
			if (nearest < 0 || distance < leastDistance) {
				leastDistance = distance;
				nearest = i;
			}
		}
		return nearest < 0 ? null : players.get(nearest);
	}

	private void collect(Iterable<? extends E> candidates, Predicate<? super E> filter) {
		for (var player : candidates) {
			if (filter.test(player)) {
				int offset = 3 * players.size();
				if (offset == positions.length) {
					positions = Arrays.copyOf(positions, 2 * offset);
				}
				positions[offset] = player.getX();
				positions[offset + 1] = player.getY();
				positions[offset + 2] = player.getZ();
				players.add(player);
			}
		}
		isStale = false;
	}
}
