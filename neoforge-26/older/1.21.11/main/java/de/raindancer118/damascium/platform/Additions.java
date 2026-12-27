package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.renderer.block.model.SingleVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPartModel;
import net.minecraft.client.resources.model.WeightedVariants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.TriState;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.quad.BakedColors;

/** What the mod loader adds to blocks, models and liquids. */
public final class Additions {
	private static final Direction[] SIDES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST,
		Direction.EAST,
		null};
	private static final ClassValue<Boolean> HIDES = overrides("hidesNeighborFace", BlockGetter.class, BlockPos.class, BlockState.class,
			BlockState.class, Direction.class);
	private static final ClassValue<Boolean> HIDES_LIQUIDS = overrides("shouldHideAdjacentFluidFace", BlockState.class, Direction.class,
			FluidState.class);
	private static final ClassValue<Boolean> GLOWS = overrides("isEmissiveRendering", BlockState.class, BlockGetter.class, BlockPos.class);
	private static final ClassValue<Boolean> DRAWS = overrides("renderFluid");

	private Additions() {}

	/** Whether a class does something else than the interface it got the method from. Without parameters any method of that name counts. */
	static ClassValue<Boolean> overrides(String name, Class<?>... parameters) {
		return new ClassValue<>() {
			@Override
			protected Boolean computeValue(Class<?> type) {
				for (var method : type.getMethods()) {
					if (method.getName().equals(name) && !method.getDeclaringClass().isInterface()
							&& (parameters.length == 0 || List.of(method.getParameterTypes()).equals(List.of(parameters)))) {
						return true;
					}
				}
				return false;
			}
		};
	}

	/** @return true if only Minecraft's own builder knows how the block looks, because that depends on more than its state and place */
	public static boolean drawsItself(BlockState state, BlockStateModel model) {
		if (glowsByPlace(state)) {
			return true;
		}
		var parts = new ArrayList<BlockModelPart>();
		return !collect(state, model, parts) || !areUsual(state, parts);
	}

	/** @return false if a mod chooses the parts of the model */
	private static boolean collect(BlockState state, BlockStateModel model, List<BlockModelPart> to) {
		if (model.getClass() == SingleVariant.class) {
			to.add(((SingleVariant) model).model);
			return true;
		}
		if (model.getClass() == WeightedVariants.class) {
			return ((WeightedVariants) model).list.unwrap().stream().allMatch(choice -> collect(state, choice.value(), to));
		}
		return model.getClass() == MultiPartModel.class
				&& ((MultiPartModel) model).shared.selectModels(state).stream().allMatch(part -> collect(state, part, to));
	}

	/** @return whether all of it gets its light in the same way, and that is one Minecraft has, too */
	private static boolean areUsual(BlockState state, List<BlockModelPart> parts) {
		for (var part : parts) {
			if (part.getClass() != SimpleModelWrapper.class || part.ambientOcclusion() == TriState.TRUE
					|| part.ambientOcclusion() != parts.getFirst().ambientOcclusion()
					|| part.getRenderType(state) != ItemBlockRenderTypes.getChunkRenderType(state)) {
				return false;
			}
			for (var side : SIDES) {
				if (!part.getQuads(side).stream().allMatch(Additions::isUsual)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isUsual(BakedQuad quad) {
		return quad.hasAmbientOcclusion() && Normals.areUsual(quad)
				&& quad.bakedColors() == BakedColors.DEFAULT;
	}

	/** @return true if the liquid in this block may not look like Minecraft's */
	public static boolean drawsItself(BlockState state, LiquidBlockRenderer liquids) {
		return HIDES_LIQUIDS.get(state.getBlock().getClass()) || DRAWS.get(IClientFluidTypeExtensions.of(state.getFluidState()).getClass());
	}

	/** @return true if a mod has drawn the liquid instead of Minecraft */
	public static boolean draw(BlockAndTintGetter level, BlockPos pos, VertexConsumer to, BlockState state) {
		return IClientFluidTypeExtensions.of(state.getFluidState()).renderFluid(state.getFluidState(), level, pos, to, state);
	}

	/** @return true if the block may hide sides of its neighbours that Minecraft would show, see {@link #shows} */
	public static boolean hidesNeighbours(BlockState state) {
		return HIDES.get(state.getBlock().getClass());
	}

	/** @return whether the side of the block shows next to a neighbour that {@link #hidesNeighbours} */
	public static boolean shows(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockState neighbour, Direction side) {
		return Block.shouldRenderFace(level, pos, state, neighbour, side);
	}

	/** @return true if the light of the block depends on the place */
	public static boolean glowsByPlace(BlockState state) {
		return state.hasDynamicLightEmission() || GLOWS.get(state.getBlock().getClass());
	}

	/** @return rain and temperature of the biome, with what other mods changed about them */
	public static Biome.ClimateSettings climate(Biome biome) {
		return biome.getModifiedClimateSettings();
	}
}
