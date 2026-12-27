package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.looks.BlockLooks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Where the looks of blocks come from. Resource packs and settings replace it.
 * @param holes whether leaves have some
 */
record BlockModels(BlockModelShaper blocks, LiquidBlockRenderer fluids, BlockColors colors, boolean holes) {
	/** The colours of one state. */
	interface Tints {
		/** @param index of {@link #tint} */
		int at(int index, BlockAndTintGetter level, BlockPos pos);
	}

	/** What the game uses at the moment. */
	static BlockModels current(Options options) {
		var game = Minecraft.getInstance();
		var renderer = game.getBlockRenderer();
		return new BlockModels(renderer.getBlockModelShaper(), renderer.liquidBlockRenderer, game.getBlockColors(),
				options.cutoutLeaves().get() || BlockLooks.needsHoles(Settings.get()));
	}

	BlockStateModel model(BlockState state) {
		return blocks.getBlockModel(state);
	}

	Tints tints(BlockState state) {
		return (index, level, pos) -> colors.getColor(state, level, pos, index);
	}

	/** @return the colour where there is no world */
	int plainTint(BlockState state, int index) {
		return colors.getColor(state, null, null, index);
	}

	/** @return the texture of what flies around when the block breaks */
	TextureAtlasSprite pieces(BlockState state) {
		return blocks.getParticleIcon(state);
	}

	/** @return the textures of water: that of still water, and the others */
	List<TextureAtlasSprite> water() {
		return List.of(fluids.waterStill, fluids.waterFlowing, fluids.waterOverlay);
	}

	/** @return where all quads of the block belong. They cannot say it themselves yet */
	int layer(BlockState state) {
		if (state.getBlock() instanceof LeavesBlock) {
			return holes ? Layer.CUTOUT : Layer.SOLID;
		}
		return Layer.of(ItemBlockRenderTypes.getChunkRenderType(state));
	}

	int liquidLayer(BlockState state) {
		return Layer.of(ItemBlockRenderTypes.getRenderLayer(state.getFluidState()));
	}

	static int layer(BakedQuad quad) {
		return Layer.OWN;
	}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.sprite();
	}

	/** @return which of the block's colours the quad gets, -1 for none */
	static int tint(BakedQuad quad) {
		return quad.tintIndex();
	}

	/** @return how much light the quad gives itself */
	static int emission(BakedQuad quad) {
		return quad.lightEmission();
	}
}
