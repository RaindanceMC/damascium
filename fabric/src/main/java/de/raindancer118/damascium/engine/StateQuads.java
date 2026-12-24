package de.raindancer118.damascium.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * All quads of a state, if only the random number of the place chooses between them. That is true for Minecraft's own models, which
 * otherwise get asked for every side of every block, and some draw the same number each time and put together a new list.
 */
final class StateQuads {
	/** Those that no neighbour can cover come after the six sides. */
	static final int ALWAYS = 6;
	/** For models that have to be asked each time. */
	static final StateQuads UNKNOWN = new StateQuads(new Part[0], false, false);
	private static final Direction[] SIDES = Arrays.copyOf(Direction.values(), ALWAYS + 1);
	private static final PackedQuad[] NONE = {};
	/** Seeds to compare the answers with. */
	private static final int SAMPLES = 8;

	/** One way the block can look, or a part of it. */
	static final class Look {
		final PackedQuad[][] quads = new PackedQuad[ALWAYS + 1][];
		/** One bit for each side that is covered completely. */
		int whole;

		void set(int side, List<BakedQuad> from) {
			var baked = from.isEmpty() ? NONE : new PackedQuad[from.size()];
			whole &= ~(1 << side);
			for (int i = 0; i < baked.length; i++) {
				baked[i] = PackedQuad.of(from.get(i));
				whole |= baked[i].whole ? 1 << side : 0;
			}
			quads[side] = baked;
		}
	}

	private record Part(Look[] looks, int[] weights, int total) {
		static Part fixed(Look look) {
			return new Part(new Look[] {look}, null, 1);
		}

		/** @param number may be negative like Minecraft's, the first one wins then */
		Look pick(int number) {
			int left = number % total;
			for (int i = 0;; i++) {
				left -= weights[i];
				if (left < 0) {
					return looks[i];
				}
			}
		}
	}

	private final Part[] parts;
	/** The model draws one number for all its parts, and those another one with that as the seed. */
	private final boolean nested;
	/** If there is nothing to choose. */
	private final Look only;
	final boolean smooth;

	private StateQuads(Part[] parts, boolean nested, boolean smooth) {
		this.parts = parts;
		this.nested = nested;
		this.smooth = smooth;
		only = parts.length == 1 && parts[0].looks.length == 1 ? parts[0].looks[0] : null;
	}

	int parts() {
		return parts.length;
	}

	boolean isRandom() {
		return only == null;
	}

	/**
	 * @param seed only matters if it {@link #isRandom}.
	 * @param to gets one look per part
	 */
	void choose(long seed, RandomSource random, Look[] to) {
		if (only != null) {
			to[0] = only;
			return;
		}
		random.setSeed(seed);
		if (nested) {
			random.setSeed(random.nextLong());
		}
		int number = Math.abs((int) random.nextLong());
		for (int i = 0; i < parts.length; i++) {
			to[i] = parts[i].weights == null ? parts[i].looks[0] : parts[i].pick(number);
		}
	}

	static StateQuads of(BlockState state, BakedModel model) {
		// Models of several parts remember for each state which ones those are, in a map that is not made for several threads
		synchronized (model) {
			var faces = take(state, model);
			return faces != null && faces.agreesWith(state, model) ? faces : UNKNOWN;
		}
	}

	private static StateQuads take(BlockState state, BakedModel model) {
		if (model.getClass() != MultiPartBakedModel.class) {
			var part = part(state, model);
			return part == null ? null : new StateQuads(new Part[] {part}, false, model.useAmbientOcclusion());
		}
		var parts = new ArrayList<Part>();
		boolean random = false;
		for (var selector : ((MultiPartBakedModel) model).selectors) {
			if (selector.getLeft().test(state)) {
				var part = part(state, selector.getRight());
				if (part == null) {
					return null;
				}
				parts.add(part);
				random |= part.weights != null;
			}
		}
		return new StateQuads(random ? parts.toArray(Part[]::new) : new Part[] {Part.fixed(together(parts))}, random,
				model.useAmbientOcclusion());
	}

	private static Look together(List<Part> parts) {
		var all = new Look();
		for (int side = 0; side <= ALWAYS; side++) {
			var quads = new ArrayList<BakedQuad>();
			for (var part : parts) {
				for (var baked : part.looks[0].quads[side]) {
					quads.add(baked.quad);
				}
			}
			all.set(side, quads);
		}
		return all;
	}

	/** @return null if the model is none of Minecraft's */
	private static Part part(BlockState state, BakedModel model) {
		if (model.getClass() == SimpleBakedModel.class) {
			var look = new Look();
			var unused = RandomSource.create(0);
			for (int side = 0; side <= ALWAYS; side++) {
				look.set(side, model.getQuads(state, SIDES[side], unused));
			}
			return Part.fixed(look);
		}
		if (model.getClass() != WeightedBakedModel.class) {
			return null;
		}
		var choice = ((WeightedBakedModel) model).list;
		var looks = new Look[choice.size()];
		int[] weights = new int[looks.length];
		int total = 0;
		for (int i = 0; i < looks.length; i++) {
			var part = part(state, choice.get(i).data());
			if (part == null || part.weights != null) {
				return null;
			}
			looks[i] = part.looks[0];
			weights[i] = choice.get(i).weight().asInt();
			total += weights[i];
		}
		return total == 0 ? null : new Part(looks, weights, total);
	}

	/** Other mods may have changed the classes, or the loader. */
	private boolean agreesWith(BlockState state, BakedModel model) {
		var random = RandomSource.create();
		var chosen = new Look[Math.max(1, parts.length)];
		for (int seed = 0; seed < (only != null ? 1 : SAMPLES); seed++) {
			choose(seed * 0x9E3779B97F4A7C15L, random, chosen);
			for (int side = 0; side <= ALWAYS; side++) {
				random.setSeed(seed * 0x9E3779B97F4A7C15L);
				var asked = model.getQuads(state, SIDES[side], random);
				int at = 0;
				for (int part = 0; part < parts.length; part++) {
					for (var baked : chosen[part].quads[side]) {
						if (at == asked.size() || asked.get(at++) != baked.quad) {
							return false;
						}
					}
				}
				if (at != asked.size()) {
					return false;
				}
			}
		}
		return true;
	}
}
