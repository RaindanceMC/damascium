package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Bare;
import java.util.IdentityHashMap;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Where Minecraft keeps the models once they are loaded. */
final class Loaded {
	private Loaded() {}

	static BlockModels of(ModelBakery.BakingResult baked, SpriteGetter textures, boolean holes) {
		var manager = Bare.make(ModelManager.class);
		Bare.put(manager, ModelManager.class, "missingModels", baked.missingModels());
		var blocks = new BlockModelShaper(manager);
		blocks.replaceCache(new IdentityHashMap<>(baked.blockStateModels()));
		return new BlockModels(blocks, Liquids.of(textures), BlockColors.createDefault(), holes);
	}

	/** @param early whether grass fails before anybody asks for its colour in a place */
	static BlockModels failing(BlockModels models, boolean early) {
		var blocks = new BlockModelShaper(models.blocks().getModelManager()) {
			@Override
			public BlockStateModel getBlockModel(BlockState state) {
				if (early && state.is(Blocks.GRASS_BLOCK)) {
					throw new NoSuchMethodError("only a test");
				}
				return models.model(state);
			}
		};
		return new BlockModels(blocks, models.fluids(), new BlockColors() {
			@Override
			public int getColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int index) {
				throw new NoSuchMethodError("only a test");
			}
		}, models.holes());
	}

	static boolean isMissing(BlockModels models, BlockState state) {
		return models.model(state) == models.blocks().getModelManager().getMissingBlockStateModel();
	}
}
