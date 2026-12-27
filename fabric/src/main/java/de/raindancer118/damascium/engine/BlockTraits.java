package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.platform.Additions;
import de.raindancer118.damascium.shading.BlockMark;
import de.raindancer118.damascium.shading.TerrainPasses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** What all blocks of one state have in common, kept in the state itself. A section asks for it thousands of times. */
public final class BlockTraits {
	public interface Holder {
		BlockTraits damascium$traits();

		void damascium$traits(BlockTraits traits);
	}

	private static final ClassValue<Boolean> SHADES_LIKE_MINECRAFT = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> block) {
			return isMinecrafts(shader(block));
		}
	};
	/** Models and layers may change with resources and settings, and then there is a new engine. */
	private static volatile int current;
	/** Packs know blocks by numbers and may want them in other layers. */
	private static volatile TerrainPasses passes;

	private final int generation;
	final BlockState state;
	final boolean air;
	/** Full block that hides whatever is behind it. Never set for blocks whose shape depends on the place. */
	final boolean solid;
	/** See {@link FaceOcclusion}. */
	final int cover;
	final boolean fluid;
	/** See {@link HiddenLiquids}. */
	final byte liquid;
	/** Nothing but a source of a liquid that Minecraft draws. */
	final boolean still;
	final boolean blockEntity;
	/** null if there is none to draw. */
	final BakedModel model;
	/** See {@link Additions#drawsItself} and {@link Additions#layer}. */
	final boolean drawsItself;
	final int layer;
	/** Null until somebody asks. */
	private StateQuads faces;
	/** See {@link BlockMark}, the second one for the liquid in the block. */
	final int mark;
	final int liquidMark;
	/** The same leaves without their holes, see {@link Foliage}. All other blocks have themselves in here. */
	final BlockTraits filled;
	final boolean leaves;
	/** Has twigs that end inside the blocks around, see {@link BlockLooks#isBushy}. */
	final boolean bushy;
	/** Like {@link #mark} for the shaded quads of a plant, which are its roots and stay where they are in the wind. */
	final int rootMark;
	/** Short grass, ferns and the tall ones. Farther away they may be left out, see {@link Settings#grassDistance}. */
	final boolean grass;
	/** What {@link Region#cell} tells besides the light from outside, if that does not depend on the place. Otherwise 0. */
	final long cell;
	/** Glows, whatever light there is. Only means something if light and shade do not depend on the place. */
	final boolean emissive;
	final int emission;
	/** Nothing but solid, or nothing but a liquid: once it is hidden nobody has to look at it. */
	final boolean plain;
	/** What this kind adds to a row, see {@link Region#visible}. */
	final long lanes;

	private BlockTraits(BlockState state, int generation, boolean filled) {
		this.state = state;
		this.generation = generation;
		var block = state.getBlock();
		air = state.isAir();
		boolean dynamic = block.hasDynamicShape();
		model = state.getRenderShape() == RenderShape.MODEL
				? Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(state)
				: null;
		drawsItself = model != null && Additions.drawsItself(state, model);
		int real = FaceOcclusion.of(state);
		cover = filled ? FaceOcclusion.WHOLE : real;
		solid = FaceOcclusion.isFull(cover);
		fluid = !state.getFluidState().isEmpty();
		liquid = liquid(state, FaceOcclusion.isFull(real));
		blockEntity = state.hasBlockEntity();
		var passes = BlockTraits.passes;
		var type = model == null ? null : Additions.layer(state, model);
		int usual = filled || type == null ? Layer.SOLID : Layer.of(type);
		layer = passes == null || filled ? usual : passes.layer(state, usual);
		mark = passes == null ? 0 : BlockMark.of(passes.id(state), false, state.getLightEmission());
		liquidMark = passes == null || !fluid ? 0
				: BlockMark.of(passes.id(state.getFluidState().createLegacyBlock()), true, state.getLightEmission());
		this.filled = !filled && block instanceof LeavesBlock && !drawsItself && coversAllSides(state, model)
				? new BlockTraits(state, generation, true)
				: this;
		leaves = filled || this.filled != this;
		bushy = BlockLooks.isBushy(model);
		rootMark = passes != null && BlockLooks.hasRoots(model) ? BlockMark.of(-1, false, state.getLightEmission()) : mark;
		grass = block instanceof TallGrassBlock || block == Blocks.TALL_GRASS || block == Blocks.LARGE_FERN;
		// Other mods may decide by the place, there is no way to tell
		boolean fixed = !dynamic && !Additions.glowsByPlace(state) && isMinecrafts(state.isViewBlocking.getClass())
				&& isMinecrafts(state.emissiveRendering.getClass()) && SHADES_LIKE_MINECRAFT.get(block.getClass());
		emissive = fixed && state.emissiveRendering(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		cell = fixed ? cell(state, emissive) : 0;
		emission = state.getLightEmission();
		boolean liquidOnly = !solid && model == null && cell != 0 && HiddenLiquids.isKnown(liquid) && !Mesher.MINECRAFTS_WAY;
		still = liquidOnly && state.getFluidState().isSource();
		plain = (solid && !fluid || liquidOnly) && !blockEntity && !leaves;
		lanes = (air ? 1L << Region.AIR : 0) | (solid ? 1L << Region.SOLID : 0) | (plain ? 1L << Region.PLAIN : 0);
	}

	static byte liquid(BlockState state, boolean solid) {
		var fluid = state.getFluidState().getType();
		boolean water = fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER;
		boolean lava = fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA;
		boolean isMinecrafts = (water || lava) && !Additions.drawsItself(state, fluid);
		return HiddenLiquids.kind(water && isMinecrafts, lava && isMinecrafts, solid);
	}

	private static long cell(BlockState state, boolean emissive) {
		boolean air = state.isAir();
		boolean letsLightBy = air || !state.isViewBlocking(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
				|| state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == 0;
		float shade = air ? 1 : state.getShadeBrightness(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		return Region.KNOWN | (letsLightBy ? Region.LETS_LIGHT_BY : 0) | (emissive ? Region.FULL_LIGHT : 0) | Region.shaded(shade);
	}

	/** Leaves of other mods may be smaller than a block, and then something can be seen past them. */
	private static boolean coversAllSides(BlockState state, BakedModel model) {
		if (model == null) {
			return false;
		}
		var random = RandomSource.create(0);
		for (var side : Direction.values()) {
			if (model.getQuads(state, side, random).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/** Only for blocks with a model. Neighbours never need it, and they are most. */
	StateQuads faces() {
		var faces = this.faces;
		if (faces == null) {
			this.faces = faces = StateQuads.of(state, model);
		}
		return faces;
	}

	static BlockTraits of(BlockState state) {
		var known = ((Holder) state).damascium$traits();
		if (known == null || known.generation != current) {
			known = new BlockTraits(state, current, false);
			((Holder) state).damascium$traits(known);
		}
		return known;
	}

	static void forget(TerrainPasses next) {
		passes = next;
		current++;
	}

	/** Everything that is known stays right, but the last pack is not kept alive any longer. */
	static void follow(TerrainPasses same) {
		passes = same;
	}

	private static boolean isMinecrafts(Class<?> type) {
		return type.getName().startsWith("net.minecraft.");
	}

	/** @return who decides how dark a block makes its corners. Found by its shape, the name differs between development and game. */
	private static Class<?> shader(Class<?> block) {
		for (var type = block; type != BlockBehaviour.class; type = type.getSuperclass()) {
			for (var method : type.getDeclaredMethods()) {
				var parameters = method.getParameterTypes();
				if (method.getReturnType() == float.class && parameters.length == 3 && parameters[0] == BlockState.class
						&& parameters[1] == BlockGetter.class && parameters[2] == BlockPos.class) {
					return type;
				}
			}
		}
		return BlockBehaviour.class;
	}
}
