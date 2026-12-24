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

/** Finds out on all cores which state has which model. A block knows nothing of the others. See docs/proof/start.md, theorem 11. */
public final class StateModels {
	private static final int BLOCKS_AT_ONCE = 8;

	/** What a {@link BlockStateModelLoader} hides */
	public interface Loader {
		void damascium$load(ResourceLocation id, StateDefinition<Block, BlockState> definition);

		Object2IntMap<BlockState> damascium$groups();

		/** The number of the next group. The first one is 1, and 0 stands for all states that cannot be seen. */
		int damascium$nextGroup();
	}

	private record Part(Loader loader, List<Pair<ModelResourceLocation, UnbakedModel>> models) {}

	private StateModels() {}

	/**
	 * @param more definitions that belong to no block, they come first
	 * @param loader makes one that hands its models to what it is given
	 * @return the number of the next group
	 */
	public static int load(Map<ResourceLocation, StateDefinition<Block, BlockState>> more,
			Function<BiConsumer<ModelResourceLocation, UnbakedModel>, BlockStateModelLoader> loader,
			BiConsumer<ModelResourceLocation, UnbakedModel> models, Object2IntMap<BlockState> groups, int nextGroup) {
		var blocks = new ArrayList<>(more.entrySet());
		for (var block : BuiltInRegistries.BLOCK) {
			blocks.add(Map.entry(block.builtInRegistryHolder().key().location(), block.getStateDefinition()));
		}
		var parts = IntStream.rangeClosed(0, (blocks.size() - 1) / BLOCKS_AT_ONCE).parallel().mapToObj(number -> {
			var found = new ArrayList<Pair<ModelResourceLocation, UnbakedModel>>();
			var own = (Loader) loader.apply((name, model) -> found.add(Pair.of(name, model)));
			int start = number * BLOCKS_AT_ONCE;
			blocks.subList(start, Math.min(start + BLOCKS_AT_ONCE, blocks.size()))
					.forEach(block -> own.damascium$load(block.getKey(), block.getValue()));
			return new Part(own, found);
		}).toList();
		for (var part : parts) {
			part.models.forEach(model -> models.accept(model.getFirst(), model.getSecond()));
			int before = nextGroup - 1;
			part.loader.damascium$groups().forEach((state, group) -> groups.put(state, group == 0 ? 0 : before + group));
			nextGroup = before + part.loader.damascium$nextGroup();
		}
		return nextGroup;
	}
}
