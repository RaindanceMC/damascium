package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;

/** Who is closest to many places, as long as nobody moves. See docs/proof/world.md, theorem 24. */
public final class NearestPlayers<E extends Entity> {
	private final List<E> found = new ArrayList<>();
	private double[] places = new double[3 * 8];
	private boolean isOld = true;

	/** Somebody may move from here on. */
	public void forget() {
		isOld = true;
		found.clear();
	}

	/** @param counts who may be found at all */
	public E find(Iterable<? extends E> all, Predicate<? super E> counts, double x, double y, double z) {
		if (isOld) {
			look(all, counts);
		}
		double least = -1.0;
		int best = -1;
		for (int i = 0; i < found.size(); i++) {
			double toX = places[3 * i] - x;
			double toY = places[3 * i + 1] - y;
			double toZ = places[3 * i + 2] - z;
			double distance = toX * toX + toY * toY + toZ * toZ;
			if (least == -1.0 || distance < least) {
				least = distance;
				best = i;
			}
		}
		return best < 0 ? null : found.get(best);
	}

	private void look(Iterable<? extends E> all, Predicate<? super E> counts) {
		for (var one : all) {
			if (counts.test(one)) {
				int at = 3 * found.size();
				if (at == places.length) {
					places = Arrays.copyOf(places, 2 * at);
				}
				places[at] = one.getX();
				places[at + 1] = one.getY();
				places[at + 2] = one.getZ();
				found.add(one);
			}
		}
		isOld = false;
	}
}
