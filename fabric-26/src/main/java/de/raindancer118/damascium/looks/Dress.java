package de.raindancer118.damascium.looks;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;

/** One way to change the shape of blocks, see {@link Tailor}. */
@FunctionalInterface
interface Dress {
	/** Quads by the side whose neighbour can hide them, null for those that nobody can. */
	final class Quads {
		private final List<BakedQuad> free = new ArrayList<>();
		private final Map<Direction, List<BakedQuad>> bySide = new EnumMap<>(Direction.class);

		Quads() {
			for (var side : Direction.values()) {
				bySide.put(side, new ArrayList<>());
			}
		}

		Quads(BlockStateModelPart model) {
			free.addAll(model.getQuads(null));
			for (var side : Direction.values()) {
				bySide.put(side, new ArrayList<>(model.getQuads(side)));
			}
		}

		List<BakedQuad> at(Direction side) {
			return side == null ? free : bySide.get(side);
		}

		QuadCollection collect() {
			var all = new QuadCollection.Builder();
			free.forEach(all::addUnculledFace);
			bySide.forEach((side, quads) -> quads.forEach(quad -> all.addCulledFace(side, quad)));
			return all.build();
		}
	}

	/**
	 * @param quads of the model, to be changed
	 * @param variant from 0, for blocks that should not all look the same
	 * @return false to leave the model as it is
	 */
	boolean change(Quads quads, int variant);
}
