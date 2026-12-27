package de.raindancer118.damascium.looks;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Puts a dress on models. Only Minecraft's own kinds are changed, and come out as such again. Nothing is known about those of other mods.
 * Many states share a model or the parts of one, and still do afterwards.
 */
final class Tailor {
	private final Dress dress;
	private final int variants;
	private final boolean isPart;
	private final Map<BlockStateModel, BlockStateModel> dressed = new IdentityHashMap<>();
	private final Map<MultiPartModel.SharedBakedState, MultiPartModel.SharedBakedState> parts = new IdentityHashMap<>();

	/** @param isPart whether a model of several parts gets another one, and keeps the others */
	private Tailor(Dress dress, int variants, boolean isPart) {
		this.dress = dress;
		this.variants = variants;
		this.isPart = isPart;
	}

	/** @param variants how many looks each model gets */
	static Tailor changing(Dress dress, int variants) {
		return new Tailor(dress, variants, false);
	}

	/** For quads that are always there. */
	static Tailor adding(Dress dress) {
		return new Tailor(dress, 1, true);
	}

	BlockStateModel dress(BlockState state, BlockStateModel model) {
		if (model.getClass() == MultiPartModel.class) {
			return new MultiPartModel(parts.computeIfAbsent(((MultiPartModel) model).shared, this::dressParts), state);
		}
		return dressed.computeIfAbsent(model, this::dressOne);
	}

	private MultiPartModel.SharedBakedState dressParts(MultiPartModel.SharedBakedState shared) {
		var all = new ArrayList<MultiPartModel.Selector<BlockStateModel>>();
		if (!isPart) {
			shared.selectors.forEach(part -> all.add(part.with(dressed.computeIfAbsent(part.model(), this::dressOne))));
			return new MultiPartModel.SharedBakedState(all);
		}
		all.addAll(shared.selectors);
		shared.selectors.stream().flatMap(part -> choice(part.model()).stream()).filter(look -> isPlain(look.value())).findFirst()
				.ifPresent(like -> {
					var quads = new Dress.Quads();
					dress.change(quads, 0);
					all.add(new MultiPartModel.Selector<>(any -> true, with(plain(like.value()), quads)));
				});
		return new MultiPartModel.SharedBakedState(all);
	}

	private BlockStateModel dressOne(BlockStateModel model) {
		var choice = choice(model);
		if (!choice.stream().allMatch(look -> isPlain(look.value()))
				|| choice.stream().noneMatch(look -> dress.change(new Dress.Quads(plain(look.value())), 0))) {
			return model;
		}
		var looks = choice.stream().flatMap(look -> IntStream.range(0, variants)
				.mapToObj(variant -> new Weighted<>(one(look.value(), variant), look.weight()))).toList();
		return looks.size() == 1 ? looks.getFirst().value() : new WeightedVariants(WeightedList.of(looks));
	}

	private BlockStateModel one(BlockStateModel model, int variant) {
		var quads = new Dress.Quads(plain(model));
		return dress.change(quads, variant) ? with(plain(model), quads) : model;
	}

	private static List<Weighted<BlockStateModel>> choice(BlockStateModel model) {
		return model.getClass() == WeightedVariants.class ? ((WeightedVariants) model).list.unwrap() : List.of(new Weighted<>(model, 1));
	}

	private static boolean isPlain(BlockStateModel model) {
		return model.getClass() == SingleVariant.class && ((SingleVariant) model).model.getClass() == SimpleModelWrapper.class;
	}

	private static SimpleModelWrapper plain(BlockStateModel model) {
		return (SimpleModelWrapper) ((SingleVariant) model).model;
	}

	private static BlockStateModel with(SimpleModelWrapper like, Dress.Quads quads) {
		return new SingleVariant(new SimpleModelWrapper(quads.collect(), like.useAmbientOcclusion(), like.particleMaterial()));
	}
}
