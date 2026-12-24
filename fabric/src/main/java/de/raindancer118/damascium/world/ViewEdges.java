package de.raindancer118.damascium.world;

import java.util.function.Consumer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

/** What changes in the circle of chunks that a player gets when it moves. See docs/proof/world.md, theorem 30. */
public final class ViewEdges {
	private ViewEdges() {}

	/**
	 * @return the largest distance in one direction at which a chunk is in the circle, for each distance in the other one. The last one is
	 * -1
	 */
	static int[] halves(int viewDistance) {
		var halves = new int[viewDistance + 3];
		int half = viewDistance + 2;
		for (int i = 0; i < halves.length; i++) {
			while (half >= 0 && !ChunkTrackingView.isWithinDistance(0, 0, viewDistance, i, half, true)) {
				half--;
			}
			halves[i] = half;
		}
		return halves;
	}

	/** Like {@link ChunkTrackingView#difference}, for two circles that are close to each other. */
	public static void difference(ChunkTrackingView.Positioned from, ChunkTrackingView.Positioned to, Consumer<ChunkPos> come,
			Consumer<ChunkPos> go) {
		var before = halves(from.viewDistance());
		var after = from.viewDistance() == to.viewDistance() ? before : halves(to.viewDistance());
		int last = Math.max(from.center().x + before.length, to.center().x + after.length);
		for (int x = Math.min(from.center().x - before.length, to.center().x - after.length); x <= last; x++) {
			int was = half(before, x - from.center().x);
			int is = half(after, x - to.center().x);
			if (was < 0 && is < 0) {
				continue;
			}
			// An empty row lies in the middle of the other one
			int wasFirst = (was < 0 ? to : from).center().z - was;
			int wasLast = (was < 0 ? to : from).center().z + was;
			int isFirst = (is < 0 ? from : to).center().z - is;
			int isLast = (is < 0 ? from : to).center().z + is;
			for (int z = Math.min(wasFirst, isFirst), end = Math.max(wasLast, isLast); z <= end; z++) {
				boolean had = z >= wasFirst && z <= wasLast;
				boolean has = z >= isFirst && z <= isLast;
				if (had && has) {
					z = Math.min(wasLast, isLast);
				} else if (has) {
					come.accept(new ChunkPos(x, z));
				} else if (had) {
					go.accept(new ChunkPos(x, z));
				}
			}
		}
	}

	private static int half(int[] halves, int distance) {
		distance = Math.abs(distance);
		return distance < halves.length ? halves[distance] : -1;
	}
}
