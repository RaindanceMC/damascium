package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.platform.Additions;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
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
	/** With these there is a new engine, too. */
	private static volatile BlockModels current;
	/** Null without a shader pack. */
	private static volatile PackLook currentPack;

	private final BlockModels models;
	private final PackLook pack;
	final BlockState state;
	final boolean air;
	/** Full block that hides whatever is behind it. */
	final boolean solid;
	/** Minecraft's idea of that. The same, unless a mod has a hollow block with six closed sides. */
	final boolean blocksSight;
	/** See {@link FaceOcclusion}. */
	final int cover;
	/** See {@link Additions#hidesNeighbours}. */
	final boolean hides;
	final boolean fluid;
	/** See {@link HiddenLiquids}. */
	final byte liquid;
	final int liquidLayer;
	/** Nothing but a source of a liquid that Minecraft draws. */
	final boolean still;
	final boolean blockEntity;
	/** null if there is none to draw. */
	final BlockStateModel model;
	/** See {@link Additions#drawsItself}. */
	final boolean drawsItself;
	/** What gives its quads their colours. */
	final BlockModels.Tints tints;
	/** Null until somebody asks. */
	private StateQuads faces;
	/** The same leaves without their holes, see {@link Foliage}. All other blocks have themselves in here. */
	final BlockTraits filled;
	final boolean leaves;
	/** Has twigs that end inside the blocks around, see {@link BlockLooks#isBushy}. */
	final boolean bushy;
	/** Short grass, ferns and the tall ones. Farther away they may be left out, see {@link Settings#grassDistance}. */
	final boolean grass;
	/** See {@link BlockModels#layer(BlockState)}. */
	final int layer;
	/** What {@link Region#cell} tells besides the light from outside, if that does not depend on the place. Otherwise 0. */
	final long cell;
	/** See BlockMark, 0 without a shader pack. */
	final int mark;
	/** The same for the liquid in it. */
	final int liquidMark;
	/** Glows, whatever light there is. Only known if {@link #cell} is. */
	final boolean emissive;
	final int emission;
	/** See {@link Additions#glowsByPlace}. */
	final boolean glowsByPlace;
	/** Nothing but solid, or nothing but a liquid: once it is hidden nobody has to look at it. */
	final boolean plain;
	/** What this kind adds to a row, see {@link Region#visible}. */
	final long lanes;

	private BlockTraits(BlockState state, BlockModels models, PackLook pack, boolean filled) {
		this.state = state;
		this.models = models;
		this.pack = pack;
		var block = state.getBlock();
		air = state.isAir();
		model = state.getRenderShape() == RenderShape.MODEL ? models.model(state) : null;
		drawsItself = model != null && Additions.drawsItself(state, model);
		tints = models.tints(state);
		int real = FaceOcclusion.of(state);
		cover = filled ? FaceOcclusion.WHOLE : real;
		hides = Additions.hidesNeighbours(state);
		blocksSight = filled || state.isSolidRender();
		solid = cover == FaceOcclusion.WHOLE && blocksSight;
		fluid = !state.getFluidState().isEmpty();
		var type = state.getFluidState().getType();
		boolean isMinecrafts = fluid && !Additions.drawsItself(state, models.fluids());
		liquid = HiddenLiquids.kind(isMinecrafts && type == Fluids.WATER, isMinecrafts && type == Fluids.LAVA, real == FaceOcclusion.WHOLE);
		liquidLayer = models.liquidLayer(state);
		blockEntity = state.hasBlockEntity();
		int usual = filled ? Layer.SOLID : models.layer(state);
		layer = pack == null || filled ? usual : pack.layer(state, usual);
		mark = pack == null ? 0 : pack.mark(state);
		liquidMark = pack == null || !fluid ? 0 : pack.liquidMark(state);
		this.filled = !filled && block instanceof LeavesBlock && !drawsItself && coversAllSides()
				? new BlockTraits(state, models, pack, true)
				: this;
		leaves = filled || this.filled != this;
		bushy = BlockLooks.isBushy(model);
		grass = block instanceof TallGrassBlock || block == Blocks.TALL_GRASS || block == Blocks.LARGE_FERN;
		// Other mods may decide by the place, there is no way to tell
		glowsByPlace = Additions.glowsByPlace(state);
		boolean fixed = !block.hasDynamicShape() && !glowsByPlace && Version.isSameEverywhere(state)
				&& SHADES_LIKE_MINECRAFT.get(block.getClass());
		emissive = fixed && Game.glows(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		emission = state.getLightEmission();
		cell = fixed ? cell(state, emissive) : 0;
		boolean liquidOnly = !solid && model == null && cell != 0 && HiddenLiquids.isKnown(liquid);
		still = liquidOnly && state.getFluidState().isSource();
		plain = (solid && !fluid || liquidOnly) && !blockEntity && !leaves;
		lanes = (air ? 1L << Region.AIR : 0) | (solid ? 1L << Region.SOLID : 0) | (plain ? 1L << Region.PLAIN : 0);
	}

	private static long cell(BlockState state, boolean emissive) {
		return Region.KNOWN | (Version.letsLightBy(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? Region.LETS_LIGHT_BY : 0)
				| (emissive ? Region.FULL_LIGHT : 0)
				| Region.shaded(state.getShadeBrightness(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	/** Leaves of other mods may be smaller than a block, and then something can be seen past them. */
	private boolean coversAllSides() {
		if (model == null) {
			return false;
		}
		return new StateQuads.Asker().ask(model, 0, Layer.SOLID).whole == 0b111111;
	}

	/** Only for blocks with a model. Neighbours never need it, and they are most. */
	StateQuads faces() {
		var faces = this.faces;
		if (faces == null) {
			this.faces = faces = StateQuads.of(state, model, layer);
		}
		return faces;
	}

	/** If {@link #faces} does not know. */
	StateQuads.Look ask(StateQuads.Asker asker, long seed) {
		return asker.ask(model, seed, layer);
	}

	static BlockTraits of(BlockState state) {
		var known = ((Holder) state).damascium$traits();
		var models = current;
		var pack = currentPack;
		if (known == null || known.models != models || known.pack != pack) {
			known = new BlockTraits(state, models, pack, false);
			((Holder) state).damascium$traits(known);
		}
		return known;
	}

	static void forget(BlockModels next) {
		forget(next, null);
	}

	static void forget(BlockModels next, PackLook pack) {
		current = next;
		currentPack = pack;
	}

	private static boolean isMinecrafts(Class<?> type) {
		return type.getName().startsWith("net.minecraft.") && !ForeignMixins.isIn(type, BlockTraits::shades);
	}

	/** @return who decides how dark a block makes its corners */
	private static Class<?> shader(Class<?> block) {
		for (var type = block; type != BlockBehaviour.class; type = type.getSuperclass()) {
			for (var method : type.getDeclaredMethods()) {
				if (shades(method)) {
					return type;
				}
			}
		}
		return BlockBehaviour.class;
	}

	private static boolean shades(Method method) {
		return method.getReturnType() == float.class
				&& List.of(method.getParameterTypes()).equals(List.of(BlockState.class, BlockGetter.class, BlockPos.class));
	}
}
