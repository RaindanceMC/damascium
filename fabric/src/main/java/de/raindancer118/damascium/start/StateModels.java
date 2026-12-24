package de.raindancer118.damascium.start;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Finds out on all cores which block state has which model. The states of one block have nothing to do with those of another, so each part
 * of the blocks gets a loader of its own, and the results are put together in the order of Minecraft. Theorem 11 of docs/proof/start.md.
 */
public final class StateModels {
	/** What a {@link BlockStateModelLoader} hides. */
	public interface Loader {
		void damascium$load(ResourceLocation id, StateDefinition<Block, BlockState> definition);

		/** @return for each state a number that is the same for states that look the same */
		Object2IntMap<BlockState> damascium$groups();

		/** @return the number of the next group. The first one is 1, and 0 stands for all states that cannot be seen. */
		int damascium$nextGroup();
	}

	/** What one loader has found. */
	private record Part(Loader loader, List<Pair<ModelResourceLocation, UnbakedModel>> models) {}

	private static final int BLOCKS_PER_PART = 8;

	private StateModels() {}

	/**
	 * @param staticDefinitions belong to no block and come first
	 * @param createLoader makes a loader that hands its models to what it is given
	 * @param models gets all models
	 * @param groups gets the groups of all states
	 * @return the number of the next group
	 */
	public static int load(Map<ResourceLocation, StateDefinition<Block, BlockState>> staticDefinitions,
			Function<BiConsumer<ModelResourceLocation, UnbakedModel>, BlockStateModelLoader> createLoader,
			BiConsumer<ModelResourceLocation, UnbakedModel> models, Object2IntMap<BlockState> groups, int nextGroup) {
		var definitions = new ArrayList<>(staticDefinitions.entrySet());
		for (var block : BuiltInRegistries.BLOCK) {
			definitions.add(Map.entry(block.builtInRegistryHolder().key().location(), block.getStateDefinition()));
		}
		var parts = IntStream.rangeClosed(0, (definitions.size() - 1) / BLOCKS_PER_PART).parallel().mapToObj(number -> {
			int start = number * BLOCKS_PER_PART;
			return load(definitions.subList(start, Math.min(start + BLOCKS_PER_PART, definitions.size())), createLoader);
		}).toList();
		for (var part : parts) {
			part.models.forEach(model -> models.accept(model.getFirst(), model.getSecond()));
			// Each loader has counted from 1
			int offset = nextGroup - 1;
			part.loader.damascium$groups().forEach((state, group) -> groups.put(state, group == 0 ? 0 : offset + group));
			nextGroup = offset + part.loader.damascium$nextGroup();
		}
		return nextGroup;
	}

	private static Part load(List<Map.Entry<ResourceLocation, StateDefinition<Block, BlockState>>> definitions,
			Function<BiConsumer<ModelResourceLocation, UnbakedModel>, BlockStateModelLoader> createLoader) {
		var models = new ArrayList<Pair<ModelResourceLocation, UnbakedModel>>();
		var loader = (Loader) createLoader.apply((name, model) -> models.add(Pair.of(name, model)));
		definitions.forEach(entry -> loader.damascium$load(entry.getKey(), entry.getValue()));
		return new Part(loader, models);
	}
}
