package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Has the workers find out which sides of unbuilt sections see each other, a column at a time. That is much faster than building them, and
 * without it the search for visible sections could only get one section farther with every build.
 */
final class SightScout {
	private record Report(int column, int visit, long[] sight) {}

	private final ClientLevel level;
	private final Grid grid;
	/** First slots of the columns to look through. */
	private final IntOpenHashSet waiting = new IntOpenHashSet();
	private final ConcurrentLinkedQueue<Report> reports = new ConcurrentLinkedQueue<>();
	/** Per column how often it moved to another place, so that late reports about the old one are recognized. */
	private final int[] visits;
	private int running;

	SightScout(ClientLevel level, Grid grid) {
		this.level = level;
		this.grid = grid;
		visits = new int[grid.slots() / grid.height];
	}

	/** Looks through the column with this slot soon. */
	void add(int slot) {
		waiting.add(slot - slot % grid.height);
	}

	/** @param first the lowest slot of a column that belongs to another place in the world from now on */
	void columnMoved(int first) {
		visits[first / grid.height]++;
	}

	/** @return whether anything is known now that was not before */
	boolean takeReports() {
		boolean isNew = false;
		Report report;
		while ((report = reports.poll()) != null) {
			running--;
			if (report.visit == visits[report.column]) {
				isNew |= take(report);
			}
		}
		return isNew;
	}

	private boolean take(Report report) {
		boolean isNew = false;
		for (int i = 0; i < grid.height; i++) {
			int slot = report.column * grid.height + i;
			byte state = grid.state[slot];
			if (state == Grid.UNKNOWN || state != Grid.READY && grid.sight[slot] != report.sight[i]) {
				grid.sight[slot] = report.sight[i];
				grid.state[slot] = Grid.WAITING;
				isNew = true;
			}
		}
		return isNew;
	}

	/** @param dirty per slot whether the section has to be built, forgotten for unknown ones whose chunk has left again */
	void start(boolean[] dirty) {
		for (int first : waiting) {
			var chunk = (LevelChunk) level.getChunkSource().getChunk(grid.x(first), grid.z(first), ChunkStatus.FULL, false);
			if (chunk != null) {
				lookThrough(chunk, first / grid.height);
				continue;
			}
			// The next time it arrives counts as the first
			for (int slot = first; slot < first + grid.height; slot++) {
				dirty[slot] &= grid.state[slot] != Grid.UNKNOWN;
			}
		}
		waiting.clear();
	}

	private void lookThrough(LevelChunk chunk, int column) {
		running++;
		int visit = visits[column];
		int height = grid.height;
		Workers.submitFirst(mesher -> {
			var sight = new long[height];
			for (int i = 0; i < height; i++) {
				sight[i] = SectionSight.through(chunk.getSection(i));
			}
			reports.add(new Report(column, visit, sight));
		});
	}

	/** @return whether the workers are still looking */
	boolean isRunning() {
		return running > 0;
	}

	boolean isIdle() {
		return running == 0 && waiting.isEmpty();
	}
}
