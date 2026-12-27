package de.raindancer118.damascium.engine;

import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Where Minecraft keeps the models once they are loaded. */
final class Loaded {
	private Loaded() {}

	static BlockModels of(ModelBakery.BakingResult baked, MaterialBaker materials, boolean holes) {
		return new BlockModels(new BlockStateModelSet(new IdentityHashMap<>(baked.blockStateModels()), baked.missingModels().block()),
				new FluidStateModelSet(FluidStateModelSet.bake(materials), baked.missingModels().fluid()), BlockColors.createDefault(),
				holes);
	}

	/** @param early whether grass fails before anybody asks for its colour in a place */
	static BlockModels failing(BlockModels models, boolean early) {
		return new BlockModels(models.blocks(), models.fluids(), new BlockColors() {
			@Override
			public List<BlockTintSource> getTintSources(BlockState state) {
				if (early && state.is(Blocks.GRASS_BLOCK)) {
					throw new NoSuchMethodError("only a test");
				}
				return List.of(any -> {
					throw new NoSuchMethodError("only a test");
				});
			}
		}, models.holes());
	}

	static boolean isMissing(BlockModels models, BlockState state) {
		return models.model(state) == models.blocks().missingModel();
	}
}
