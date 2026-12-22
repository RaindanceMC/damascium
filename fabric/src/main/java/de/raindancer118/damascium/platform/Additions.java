package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/** What the mod loader adds to blocks, models, liquids and biomes, and where its light differs from Minecraft's. */
public final class Additions {
	/** Whether smooth light looks at the blocks beside a side, not one further out, and takes the right one of them for all corners (MC-43968). */
	public static final boolean FIXED_CORNERS = false;
	private static final boolean RENDERING_API = Platform.isLoaded("fabric-renderer-api-v1");
	private static final boolean FLUID_API = Platform.isLoaded("fabric-rendering-fluids-v1");

	private Additions() {
	}

	/** @return true if only {@link #draw} knows how the model looks, for example because it depends on the place */
	public static boolean drawsItself(BlockState state, BakedModel model) {
		return RENDERING_API && Rendering.drawsItself(model);
	}

	/** @return true if the liquid does not look like Minecraft's */
	public static boolean drawsItself(BlockState state, Fluid fluid) {
		return FLUID_API && Fluids.drawsItself(fluid);
	}

	/** @return the only layer of a model that does not draw itself */
	public static RenderType layer(BlockState state, BakedModel model) {
		return ItemBlockRenderTypes.getChunkRenderType(state);
	}

	/** @return true if the block may hide sides of its neighbours that Minecraft would show */
	public static boolean hidesNeighbours(BlockState state) {
		return false;
	}

	/** @return true if the light of the block depends on the place */
	public static boolean glowsByPlace(BlockState state) {
		return false;
	}

	/** Draws a model that draws itself. @param pose at the block */
	public static void draw(BlockRenderDispatcher blocks, BlockState state, BakedModel model, BlockPos pos, View region, PoseStack pose, RandomSource random, Function<RenderType, VertexConsumer> layers) {
		random.setSeed(state.getSeed(pos));
		blocks.renderBatched(state, pos, region, pose, layers.apply(layer(state, model)), true, random);
	}

	/** @return true if the quad has light or transparency of its own */
	public static boolean isSpecial(BakedQuad quad) {
		return false;
	}

	/** @return true if the quad wants the same light at all corners */
	public static boolean isFlat(BakedQuad quad) {
		return false;
	}

	/** @param color as stored in the quad, @return how opaque it gets, up to 255 */
	public static int alpha(float alpha, int color) {
		return (int) (alpha * 255.0F);
	}

	/** @return rain and temperature of the biome, with what other mods changed about them */
	public static Biome.ClimateSettings climate(Biome biome) {
		return biome.climateSettings;
	}

	/** @param own what is stored in the quad */
	public static int light(int light, int own) {
		return light;
	}

	/** Only loaded if the API is there. */
	private static final class Rendering {
		static boolean drawsItself(BakedModel model) {
			return !((FabricBakedModel) model).isVanillaAdapter();
		}
	}

	/** Only loaded if the API is there. */
	private static final class Fluids {
		static boolean drawsItself(Fluid fluid) {
			return FluidRenderHandlerRegistry.INSTANCE.getOverride(fluid) != null;
		}
	}
}
