package de.raindancer118.damascium.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

/**
 * All quads of a state, if only the random number of the place chooses between them. That is true for Minecraft's own models, which
 * otherwise get asked for every block and collect their parts in a list each time.
 */
final class StateQuads {
	/** Those that no neighbour can cover come after the six sides. */
	static final int ALWAYS = 6;
	/** For models that have to be asked each time. */
	static final StateQuads UNKNOWN = new StateQuads(new Part[0], false);
	private static final Direction[] SIDES = Arrays.copyOf(Direction.values(), ALWAYS + 1);
	/** Seeds to compare the answers with. */
	private static final int SAMPLES = 8;

	/** One way the block can look, or a part of it. The quads are in Minecraft's order. */
	static final class Look {
		private static final Look NOTHING = new Look();
		PackedQuad[] quads = new PackedQuad[8];
		/** Which side has to be free for each quad to show, or {@link #ALWAYS}. */
		byte[] sides = new byte[8];
		byte[] layers = new byte[8];
		int count;
		/** One bit for each side with any quads. */
		int covers;
		/** One bit for each side that is covered completely, without holes. */
		int whole;
		/** Decided by the first part, even if that has no quads. */
		boolean smooth;
		private boolean any;

		private void clear() {
			count = 0;
			covers = 0;
			whole = 0;
			any = false;
		}

		private void add(BlockStateModelPart part, int layer) {
			smooth = any ? smooth : part.useAmbientOcclusion();
			any = true;
			for (int side = 0; side <= ALWAYS; side++) {
				for (var quad : part.getQuads(SIDES[side])) {
					var baked = PackedQuad.of(quad);
					add(baked, side, layer == Layer.OWN ? baked.layer : layer);
				}
			}
		}

		private void add(PackedQuad quad, int side, int layer) {
			if (count == quads.length) {
				quads = Arrays.copyOf(quads, 2 * count);
				sides = Arrays.copyOf(sides, 2 * count);
				layers = Arrays.copyOf(layers, 2 * count);
			}
			quads[count] = quad;
			sides[count] = (byte) side;
			layers[count++] = (byte) layer;
			covers |= 1 << side & 0b111111;
			whole |= quad.whole && layer == Layer.SOLID && quad.direction == side ? 1 << side : 0;
		}

		private boolean isLike(Look other) {
			if (count != other.count || count > 0 && smooth != other.smooth) {
				return false;
			}
			for (int i = 0; i < count; i++) {
				if (quads[i] != other.quads[i] || sides[i] != other.sides[i]) {
					return false;
				}
			}
			return true;
		}
	}

	/** For models that have to be asked for every block. */
	static final class Asker {
		final Look look = new Look();
		private final List<BlockStateModelPart> parts = new ArrayList<>();
		private final RandomSource random = new SingleThreadedRandomSource(0);

		/** @param layer where all quads belong, or {@link Layer#OWN} */
		Look ask(BlockStateModel model, long seed, int layer) {
			random.setSeed(seed);
			parts.clear();
			model.collectParts(random, parts);
			look.clear();
			for (var part : parts) {
				look.add(part, layer);
			}
			return look;
		}
	}

	/** @param weights null if there is nothing to choose */
	private record Part(Look[] looks, int[] weights, int total) {
		Look pick(RandomSource random) {
			int left = random.nextInt(total);
			int chosen = -1;
			while (left >= 0) {
				left -= weights[++chosen];
			}
			return looks[chosen];
		}
	}

	private final Part[] parts;
	/** The model draws one number for all its parts, and those another one with that as the seed. */
	private final boolean nested;
	/** If there is nothing to choose. */
	private final Look only;

	private StateQuads(Part[] parts, boolean nested) {
		this.parts = parts;
		this.nested = nested;
		only = parts.length == 0 ? Look.NOTHING : parts.length == 1 && parts[0].weights == null ? parts[0].looks[0] : null;
	}

	/** @return how many looks {@link #choose} finds */
	int parts() {
		return only == null ? parts.length : 1;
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
		long next = nested ? random.nextLong() : seed;
		for (int i = 0; i < parts.length; i++) {
			if (parts[i].weights == null) {
				to[i] = parts[i].looks[0];
				continue;
			}
			random.setSeed(next);
			to[i] = parts[i].pick(random);
		}
	}

	static StateQuads of(BlockState state, BlockStateModel model, int layer) {
		var faces = take(state, model, layer);
		return faces != null && faces.agreesWith(model, layer) ? faces : UNKNOWN;
	}

	private static StateQuads take(BlockState state, BlockStateModel model, int layer) {
		if (model.getClass() != MultiPartModel.class) {
			var part = part(model, layer);
			return part == null ? null : new StateQuads(new Part[] {part}, false);
		}
		var parts = new ArrayList<Part>();
		// Those without a choice next to each other become one
		Look fixed = null;
		for (var chosen : ((MultiPartModel) model).shared.selectModels(state)) {
			if (chosen.getClass() == SingleVariant.class) {
				if (fixed == null) {
					fixed = new Look();
					parts.add(new Part(new Look[] {fixed}, null, 0));
				}
				fixed.add(((SingleVariant) chosen).model, layer);
				continue;
			}
			var part = part(chosen, layer);
			if (part == null) {
				return null;
			}
			parts.add(part);
			fixed = null;
		}
		return new StateQuads(parts.toArray(Part[]::new), true);
	}

	/** @return null if the model is none of Minecraft's */
	private static Part part(BlockStateModel model, int layer) {
		if (model.getClass() == SingleVariant.class) {
			var look = new Look();
			look.add(((SingleVariant) model).model, layer);
			return new Part(new Look[] {look}, null, 0);
		}
		if (model.getClass() != WeightedVariants.class) {
			return null;
		}
		var choice = ((WeightedVariants) model).list.unwrap();
		var looks = new Look[choice.size()];
		int[] weights = new int[looks.length];
		int total = 0;
		for (int i = 0; i < looks.length; i++) {
			var part = part(choice.get(i).value(), layer);
			if (part == null || part.weights != null) {
				return null;
			}
			looks[i] = part.looks[0];
			weights[i] = choice.get(i).weight();
			total += weights[i];
		}
		return total == 0 ? null : new Part(looks, weights, total);
	}

	/** Other mods may have changed the classes, or the loader. */
	private boolean agreesWith(BlockStateModel model, int layer) {
		var random = new SingleThreadedRandomSource(0);
		var chosen = new Look[Math.max(1, parts.length)];
		var asker = new Asker();
		var together = new Look();
		for (int sample = 0; sample < (only != null ? 1 : SAMPLES); sample++) {
			long seed = sample * 0x9E3779B97F4A7C15L;
			choose(seed, random, chosen);
			var asked = asker.ask(model, seed, layer);
			together.clear();
			for (int i = 0; i < parts(); i++) {
				together.smooth = i == 0 ? chosen[0].smooth : together.smooth;
				for (int quad = 0; quad < chosen[i].count; quad++) {
					together.add(chosen[i].quads[quad], chosen[i].sides[quad], chosen[i].layers[quad]);
				}
			}
			if (!asked.isLike(together)) {
				return false;
			}
		}
		return true;
	}
}
