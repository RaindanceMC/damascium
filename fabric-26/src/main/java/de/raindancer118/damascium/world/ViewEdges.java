package de.raindancer118.damascium.world;

import java.util.function.Consumer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

/**
 * Finds the chunks that come into view and leave it when a player moves. Minecraft asks for every chunk in the old and the new circle
 * whether it is in both of them. Here each row only takes a look at its two ends. Theorem 30 of docs/proof/world.md.
 */
public final class ViewEdges {
	private ViewEdges() {}

	/** Like {@link ChunkTrackingView#difference}, for two circles that overlap. */
	public static void difference(ChunkTrackingView.Positioned from, ChunkTrackingView.Positioned to, Consumer<ChunkPos> onEnter,
			Consumer<ChunkPos> onLeave) {
		var oldWidths = rowHalfWidths(from.viewDistance());
		var newWidths = from.viewDistance() == to.viewDistance() ? oldWidths : rowHalfWidths(to.viewDistance());
		int first = Math.min(from.center().x() - oldWidths.length, to.center().x() - newWidths.length);
		int last = Math.max(from.center().x() + oldWidths.length, to.center().x() + newWidths.length);
		for (int x = first; x <= last; x++) {
			int oldWidth = halfWidth(oldWidths, x - from.center().x());
			int newWidth = halfWidth(newWidths, x - to.center().x());
			if (oldWidth >= 0 || newWidth >= 0) {
				// An empty row counts as one of negative width in the middle of the other one
				int oldCenter = (oldWidth < 0 ? to : from).center().z();
				int newCenter = (newWidth < 0 ? from : to).center().z();
				rowDifference(x, oldCenter - oldWidth, oldCenter + oldWidth, newCenter - newWidth, newCenter + newWidth, onEnter, onLeave);
			}
		}
	}

	private static void rowDifference(int x, int oldFirst, int oldLast, int newFirst, int newLast, Consumer<ChunkPos> onEnter,
			Consumer<ChunkPos> onLeave) {
		int last = Math.max(oldLast, newLast);
		for (int z = Math.min(oldFirst, newFirst); z <= last; z++) {
			boolean wasInView = z >= oldFirst && z <= oldLast;
			boolean isInView = z >= newFirst && z <= newLast;
			if (wasInView && isInView) {
				// Leaps over the stretch that both rows have in common
				z = Math.min(oldLast, newLast);
			} else if (isInView) {
				onEnter.accept(new ChunkPos(x, z));
			} else if (wasInView) {
				onLeave.accept(new ChunkPos(x, z));
			}
		}
	}

	/**
	 * @return for each distance of a row from the center, how far the row goes to both sides of its middle. The last one is -1, which
	 * stands for an empty row
	 */
	static int[] rowHalfWidths(int viewDistance) {
		var halfWidths = new int[viewDistance + 3];
		int halfWidth = viewDistance + 2;
		for (int i = 0; i < halfWidths.length; i++) {
			while (halfWidth >= 0 && !ChunkTrackingView.isWithinDistance(0, 0, viewDistance, i, halfWidth, true)) {
				halfWidth--;
			}
			halfWidths[i] = halfWidth;
		}
		return halfWidths;
	}

	private static int halfWidth(int[] halfWidths, int distance) {
		int row = Math.abs(distance);
		return row < halfWidths.length ? halfWidths[row] : -1;
	}
}
