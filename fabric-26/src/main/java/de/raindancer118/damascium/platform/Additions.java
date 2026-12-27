package de.raindancer118.damascium.platform;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** What the mod loader adds to blocks, models and liquids. Fabric adds nothing that the terrain would have to know. */
public final class Additions {
	private Additions() {}

	/** @return true if only Minecraft's own builder knows how the block looks, because that depends on more than its state and place */
	public static boolean drawsItself(BlockState state, BlockStateModel model) {
		return false;
	}

	/** @return the colour of a corner, the highest byte stays as it is */
	public static int color(BakedQuad quad, int corner, int color) {
		return color;
	}

	/** @return true if the liquid in this block may not look like Minecraft's */
	public static boolean drawsItself(BlockState state, FluidStateModelSet liquids) {
		return false;
	}

	/** @return true if a mod has drawn the liquid instead of Minecraft */
	public static boolean draw(FluidRenderer renderer, FluidStateModelSet liquids, BlockAndTintGetter level, BlockPos pos,
			FluidRenderer.Output to, BlockState state) {
		return false;
	}

	/** @return true if the block may hide sides of its neighbours that Minecraft would show, see {@link #shows} */
	public static boolean hidesNeighbours(BlockState state) {
		return false;
	}

	/** @return whether the side of the block shows next to a neighbour that {@link #hidesNeighbours} */
	public static boolean shows(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockState neighbour, Direction side) {
		return Block.shouldRenderFace(state, neighbour, side);
	}

	/** @return true if the light of the block depends on the place */
	public static boolean glowsByPlace(BlockState state) {
		return false;
	}

	/** @return rain and temperature of the biome, with what other mods changed about them */
	public static Biome.ClimateSettings climate(Biome biome) {
		return biome.climateSettings;
	}
}
