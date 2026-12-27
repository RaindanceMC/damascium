package de.raindancer118.damascium.shading;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** What {@link VoxelLooks} and {@link HandPass} want to know about the models of blocks. */
final class GameModels {
	private static final int SEED = 42;

	private GameModels() {}

	private static BlockStateModel model(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state);
	}

	static boolean isTranslucent(BlockState state) {
		return ItemBlockRenderTypes.getChunkRenderType(state) == ChunkSectionLayer.TRANSLUCENT;
	}

	/** @param side null for the quads that no neighbour can hide */
	static List<BakedQuad> quads(BlockState state, Direction side) {
		var parts = new ArrayList<BlockStateModelPart>();
		model(state).collectParts(RandomSource.create(SEED), parts);
		return parts.stream().flatMap(part -> part.getQuads(side).stream()).toList();
	}

	/** The texture of what flies around when the block breaks. */
	static TextureAtlasSprite pieces(BlockState state) {
		return model(state).particleIcon();
	}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.sprite();
	}

	/** @return which of the block's colors the quad gets, -1 for none */
	static int tint(BakedQuad quad) {
		return quad.tintIndex();
	}

	/** @return as 0xRRGGBB */
	static int color(BlockState state, BlockAndTintGetter level, BlockPos pos, int tint) {
		return Minecraft.getInstance().getBlockColors().getColor(state, level, pos, tint);
	}
}
