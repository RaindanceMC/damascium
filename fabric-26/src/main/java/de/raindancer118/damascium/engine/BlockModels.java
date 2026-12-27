package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.looks.BlockLooks;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Where the looks of blocks come from. Resource packs and settings replace it.
 * @param holes whether leaves have some
 */
record BlockModels(BlockStateModelSet blocks, FluidStateModelSet fluids, BlockColors colors, boolean holes) {
	/** The colours of one state. */
	interface Tints {
		/** @param index of {@link #tint} */
		int at(int index, BlockAndTintGetter level, BlockPos pos);
	}

	/** What the game uses at the moment. */
	static BlockModels current(Options options) {
		var game = Minecraft.getInstance();
		var models = game.getModelManager();
		return new BlockModels(models.getBlockStateModelSet(), models.getFluidStateModelSet(), game.getBlockColors(),
				options.cutoutLeaves().get() || BlockLooks.needsHoles(Settings.get()));
	}

	BlockStateModel model(BlockState state) {
		return blocks.get(state);
	}

	Tints tints(BlockState state) {
		var sources = sources(state);
		return (index, level, pos) -> index >= sources.size() ? -1 : sources.get(index).colorInWorld(state, level, pos);
	}

	/** @return the colour where there is no world */
	int plainTint(BlockState state, int index) {
		var sources = sources(state);
		return index >= sources.size() ? -1 : sources.get(index).color(state);
	}

	/** Those of a liquid stand with its textures, its block only knows the colour of its pieces. */
	private List<BlockTintSource> sources(BlockState state) {
		if (!(state.getBlock() instanceof LiquidBlock)) {
			return colors.getTintSources(state);
		}
		var source = fluids.get(state.getFluidState()).tintSource();
		return source == null ? List.of() : List.of(source);
	}

	/** @return the texture of what flies around when the block breaks */
	TextureAtlasSprite pieces(BlockState state) {
		return blocks.getParticleMaterial(state).sprite();
	}

	/** @return the textures of water: that of still water, and the others if there are any */
	List<TextureAtlasSprite> water() {
		var water = fluids.get(Fluids.WATER.defaultFluidState());
		return Stream.of(water.stillMaterial(), water.flowingMaterial(), water.overlayMaterial()).filter(Objects::nonNull)
				.map(Material.Baked::sprite).toList();
	}

	/** @return where all quads of the block belong, whatever they say themselves, or {@link Layer#OWN} */
	int layer(BlockState state) {
		return ModelBlockRenderer.forceOpaque(holes, state) ? Layer.SOLID : Layer.OWN;
	}

	int liquidLayer(BlockState state) {
		return Layer.of(fluids.get(state.getFluidState()).layer());
	}

	/** @return where the quad belongs if its block does not say anything else */
	static int layer(BakedQuad quad) {
		return Layer.of(quad.materialInfo().layer());
	}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.materialInfo().sprite();
	}

	/** @return which of the block's colours the quad gets, -1 for none */
	static int tint(BakedQuad quad) {
		return quad.materialInfo().tintIndex();
	}

	/** @return how much light the quad gives itself */
	static int emission(BakedQuad quad) {
		return quad.materialInfo().lightEmission();
	}
}
