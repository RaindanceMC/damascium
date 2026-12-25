package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForgeConfig;

/** What the mod loader adds to blocks, models, liquids and biomes, and where its light differs from Minecraft's. */
public final class Additions {
	/**
	 * Whether smooth light looks at the blocks beside a side, not one further out, and takes the right one of them for all corners
	 * (MC-43968).
	 */
	public static final boolean FIXED_CORNERS = true;
	private static final ClassValue<Boolean> HIDES = overrides("hidesNeighborFace", BlockGetter.class, BlockPos.class, BlockState.class,
			BlockState.class, Direction.class);
	private static final ClassValue<Boolean> HIDES_LIQUIDS = overrides("shouldHideAdjacentFluidFace", BlockState.class, Direction.class,
			FluidState.class);
	private static final ClassValue<Boolean> DRAWS_LIQUID = overrides("renderFluid", FluidState.class, BlockAndTintGetter.class,
			BlockPos.class, VertexConsumer.class, BlockState.class);

	private Additions() {}

	/**
	 * Whether a class does something else than the interface it got the method from. Where NeoForge is too old to have that method, none
	 * does.
	 */
	static ClassValue<Boolean> overrides(String method, Class<?>... parameters) {
		return new ClassValue<>() {
			@Override
			protected Boolean computeValue(Class<?> type) {
				try {
					return !type.getMethod(method, parameters).getDeclaringClass().isInterface();
				} catch (NoSuchMethodException old) {
					return false;
				}
			}
		};
	}

	/** @return true if only {@link #draw} knows how the model looks, because it depends on the place or has several layers */
	public static boolean drawsItself(BlockState state, BakedModel model) {
		return NeoForgeConfig.CLIENT.experimentalForgeLightPipelineEnabled.get() || layer(state, model) == null;
	}

	/**
	 * Minecraft's own classes only look at the state and the random number. Two of them pass every question on to the models they consist
	 * of, so all of those have to agree.
	 *
	 * @return the only layer of a model that does not draw itself, otherwise null
	 */
	public static RenderType layer(BlockState state, BakedModel model) {
		if (model.getClass() == SimpleBakedModel.class) {
			var layers = model.getRenderTypes(state, RandomSource.create(0), ModelData.EMPTY).asList();
			return layers.size() == 1 ? layers.getFirst() : null;
		}
		if (model instanceof MultiPartBakedModel parts && model.getClass() == MultiPartBakedModel.class) {
			return common(state, parts.getSelectors(state).stream().mapToObj(i -> parts.selectors.get(i).getRight()));
		}
		if (model instanceof WeightedBakedModel choice && model.getClass() == WeightedBakedModel.class) {
			return common(state, choice.list.stream().map(WeightedEntry.Wrapper::data));
		}
		return null;
	}

	private static RenderType common(BlockState state, Stream<BakedModel> models) {
		var layers = models.map(model -> layer(state, model)).distinct().limit(2).toList();
		return layers.size() == 1 ? layers.getFirst() : null;
	}

	/**
	 * @param state any that has the model
	 * @param free quads that no neighbour can hide
	 * @param needsHoles whether the new ones have holes, no matter in which layer the model was
	 * @return the same model with other quads
	 */
	public static SimpleBakedModel withQuads(BlockState state, SimpleBakedModel model, List<BakedQuad> free,
			Map<Direction, List<BakedQuad>> bySide, boolean needsHoles) {
		var layer = needsHoles ? RenderType.cutoutMipped() : layer(state, model);
		// The second one is for items, and those have models of their own
		var layers = layer == null ? RenderTypeGroup.EMPTY : new RenderTypeGroup(layer, Sheets.cutoutBlockSheet());
		return new SimpleBakedModel(free, bySide, model.useAmbientOcclusion(), model.usesBlockLight(), model.isGui3d(),
				model.getParticleIcon(), model.getTransforms(), model.getOverrides(), layers);
	}

	/** @return true if the liquid does not look like Minecraft's */
	public static boolean drawsItself(BlockState state, Fluid fluid) {
		return HIDES_LIQUIDS.get(state.getBlock().getClass()) || DRAWS_LIQUID.get(IClientFluidTypeExtensions.of(fluid).getClass());
	}

	/** @return true if the block may hide sides of its neighbours that Minecraft would show */
	public static boolean hidesNeighbours(BlockState state) {
		return HIDES.get(state.getBlock().getClass());
	}

	/** @return true if the light of the block depends on the place */
	public static boolean glowsByPlace(BlockState state) {
		return state.hasDynamicLightEmission();
	}

	/**
	 * Draws a model that draws itself.
	 * @param pose at the block
	 */
	public static void draw(BlockRenderDispatcher blocks, BlockState state, BakedModel model, BlockPos pos, View region, PoseStack pose,
			RandomSource random, Function<RenderType, VertexConsumer> layers) {
		var data = model.getModelData(region, pos, state, region.getModelData(pos));
		random.setSeed(state.getSeed(pos));
		for (var layer : model.getRenderTypes(state, random, data)) {
			pose.pushPose();
			blocks.renderBatched(state, pos, region, pose, layers.apply(layer), true, random, data, layer);
			pose.popPose();
		}
	}

	/** @return true if the quad has light or transparency of its own */
	public static boolean isSpecial(BakedQuad quad) {
		int[] data = quad.getVertices();
		for (int at = 0; at < data.length; at += IQuadTransformer.STRIDE) {
			if (data[at + IQuadTransformer.UV2] != 0 || data[at + IQuadTransformer.COLOR] >>> 24 != 255) {
				return true;
			}
		}
		return false;
	}

	/** @return true if the quad wants the same light at all corners */
	public static boolean isFlat(BakedQuad quad) {
		return !quad.hasAmbientOcclusion();
	}

	/**
	 * @param color as stored in the quad
	 * @return how opaque it gets, up to 255
	 */
	public static int alpha(float alpha, int color) {
		return (int) (alpha * (color >>> 24) / 255.0F * 255);
	}

	/** @param own what is stored in the quad */
	public static int light(int light, int own) {
		return Math.max(light & 0xFFFF, own & 0xFFFF) | Math.max(light >>> 16, own >>> 16) << 16;
	}

	/** @return rain and temperature of the biome, with what other mods changed about them */
	public static Biome.ClimateSettings climate(Biome biome) {
		return biome.getModifiedClimateSettings();
	}
}
