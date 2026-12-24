package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.View;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ConcurrentModificationException;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * What the workers read instead of the world. A section belongs to 27 of their jobs, one copy serves all of them. See docs/PROOF.md, lemma
 * 19.
 */
final class SectionCopies {
	/**
	 * Enough for everything around the sections that come next, up to a distance of 32 chunks. Under 1 MB as long as the world has not
	 * changed since, and at most about 12.
	 */
	static final int MOST = 4096;

	/** @param changes how many the section had seen when it was copied */
	private record Kept(PalettedContainer<BlockState> of, int changes, PackedBlocks copy) {}

	private final Long2ObjectLinkedOpenHashMap<Kept> blocks = new Long2ObjectLinkedOpenHashMap<>();
	/** Only for one frame, nothing says when they change. */
	private final Long2ObjectOpenHashMap<Map<BlockPos, BlockEntity>> blockEntities = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<Map<BlockPos, Object>> told = new Long2ObjectOpenHashMap<>();

	PackedBlocks of(long place, PalettedContainer<BlockState> section) {
		int changes = ((ChangeCounter) section).damascium$changes();
		var kept = blocks.getAndMoveToLast(place);
		if (kept != null && kept.of == section && kept.changes == changes) {
			return kept.copy;
		}
		var copy = PackedBlocks.copy(section);
		blocks.putAndMoveToLast(place, new Kept(section, changes, copy));
		if (blocks.size() > MOST) {
			blocks.removeFirst();
		}
		return copy;
	}

	Map<BlockPos, BlockEntity> blockEntities(LevelChunk chunk) {
		if (chunk.getBlockEntities().isEmpty()) {
			return Map.of();
		}
		long place = chunk.getPos().toLong();
		var copy = blockEntities.get(place);
		if (copy == null) {
			blockEntities.put(place, copy = patiently(chunk.getBlockEntities()));
		}
		return copy;
	}

	/** Some mods change it from other threads. Rare, and over at once. */
	static <K, V> Map<K, V> patiently(Map<K, V> map) {
		while (true) {
			try {
				return Map.copyOf(map);
			} catch (ConcurrentModificationException again) {
				Thread.onSpinWait();
			}
		}
	}

	/** @return what the block entities of each chunk have to say, see {@link View#ask}. Null if nothing */
	@SuppressWarnings("unchecked")
	Map<BlockPos, Object>[] told(LevelChunk[] chunks) {
		Map<BlockPos, Object>[] all = null;
		for (int i = 0; View.ASKS && i < chunks.length; i++) {
			if (chunks[i] == null || chunks[i].getBlockEntities().isEmpty()) {
				continue;
			}
			long place = chunks[i].getPos().toLong();
			var own = told.get(place);
			if (own == null) {
				told.put(place, own = View.ask(blockEntities(chunks[i])));
			}
			if (!own.isEmpty()) {
				all = all == null ? new Map[chunks.length] : all;
				all[i] = own;
			}
		}
		return all;
	}

	/** Somebody wants to see it drawn again. Usually it has counted the reason itself, but a mod may write past it. */
	void changed(long place) {
		blocks.remove(place);
	}

	void nextFrame() {
		blockEntities.clear();
		told.clear();
	}

	void clear() {
		blocks.clear();
		blocks.trim(64);
		nextFrame();
	}
}
