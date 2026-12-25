package de.raindancer118.damascium.looks;

import de.raindancer118.damascium.platform.Additions;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;

/** One way to change the shape of blocks. */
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

		private Quads(BakedModel model) {
			var unused = RandomSource.create(0);
			free.addAll(model.getQuads(null, null, unused));
			for (var side : Direction.values()) {
				bySide.put(side, new ArrayList<>(model.getQuads(null, side, unused)));
			}
		}

		List<BakedQuad> at(Direction side) {
			return side == null ? free : bySide.get(side);
		}
	}

	/**
	 * @param quads of the model, to be changed
	 * @param variant from 0, for blocks that should not all look the same
	 * @return false to leave the model as it is
	 */
	boolean change(Quads quads, int variant);

	/**
	 * Only Minecraft's own kinds of models are changed, and come out as such again. Nothing is known about those of other mods.
	 *
	 * @param state any that has the model
	 * @param needsHoles whether the new quads have holes, and the block may not have had any
	 */
	default BakedModel on(BlockState state, BakedModel model, int variants, boolean needsHoles) {
		if (model instanceof MultiPartBakedModel parts && model.getClass() == MultiPartBakedModel.class) {
			return new MultiPartBakedModel(parts.selectors.stream()
					.map(part -> Pair.of(part.getLeft(), on(state, part.getRight(), variants, needsHoles))).toList());
		}
		var choice = choice(model);
		if (choice.stream().anyMatch(entry -> entry.data().getClass() != SimpleBakedModel.class)) {
			return model;
		}
		boolean changes = choice.stream().anyMatch(entry -> change(new Quads(entry.data()), 0));
		if (!changes) {
			return model;
		}
		var looks = choice.stream().flatMap(entry -> IntStream.range(0, variants)
				.mapToObj(variant -> WeightedEntry.wrap(one(state, (SimpleBakedModel) entry.data(), variant, needsHoles),
						entry.weight().asInt())))
				.toList();
		return looks.size() == 1 ? looks.getFirst().data() : new WeightedBakedModel(looks);
	}

	/** Adds quads that are always there. A model of several parts gets another one for them. */
	static BakedModel add(BlockState state, BakedModel model, Consumer<Quads> more) {
		if (!(model instanceof MultiPartBakedModel parts) || model.getClass() != MultiPartBakedModel.class) {
			Dress adding = (quads, variant) -> {
				more.accept(quads);
				return true;
			};
			return adding.on(state, model, 1, false);
		}
		var like = parts.selectors.stream().flatMap(part -> choice(part.getRight()).stream()).map(WeightedEntry.Wrapper::data)
				.filter(part -> part.getClass() == SimpleBakedModel.class).findFirst();
		if (like.isEmpty()) {
			return model;
		}
		var quads = new Quads();
		more.accept(quads);
		var all = new ArrayList<>(parts.selectors);
		all.add(Pair.of(any -> true, Additions.withQuads(state, (SimpleBakedModel) like.get(), quads.free, quads.bySide, false)));
		return new MultiPartBakedModel(all);
	}

	private static List<WeightedEntry.Wrapper<BakedModel>> choice(BakedModel model) {
		return model instanceof WeightedBakedModel choice && model.getClass() == WeightedBakedModel.class ? choice.list
				: List.of(WeightedEntry.wrap(model, 1));
	}

	private BakedModel one(BlockState state, SimpleBakedModel model, int variant, boolean needsHoles) {
		var quads = new Quads(model);
		return change(quads, variant) ? Additions.withQuads(state, model, quads.free, quads.bySide, needsHoles) : model;
	}
}
