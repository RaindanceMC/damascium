package de.raindancer118.damascium.horizon;

import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What blocks become far away as far as a server can tell, which has no textures. Comes to the same as {@link Substances} for the blocks of
 * Minecraft that whole landscapes are made of. For several threads.
 */
final class BlockShapes implements ChunkScan.Meaning {
	/** How much of a block its shape has to fill to be solid. */
	static final double LEAST_FILLED = 0.4;
	private static final double LEAST_COVERED = 0.5;
	/** How much of one of its sides something has to reach over to count as a plant. */
	private static final double LEAST_UPRIGHT = 0.25;

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	/** What {@link ChunkScan.Meaning} wants to know about a state. */
	private record Kind(Substance substance, int look, int plant) {}

	private final AtomicReferenceArray<Kind> kinds = new AtomicReferenceArray<>(Block.BLOCK_STATE_REGISTRY.size());

	@Override
	public Substance substance(int state) {
		return kind(state).substance;
	}

	/** Far away, the states of a block look alike. */
	@Override
	public int look(int state) {
		return kind(state).look;
	}

	@Override
	public int cover(int state) {
		return Covers.number(look(state));
	}

	/** Everything that a player's {@link Substances} may find something in, those leave out the rest. */
	@Override
	public int plant(int state) {
		return kind(state).plant;
	}

	private Kind kind(int state) {
		var kind = kinds.get(state);
		if (kind == null) {
			kind = findSafely(Block.stateById(state));
			kinds.set(state, kind);
		}
		return kind;
	}

	/** Blocks of other mods may expect more of a world than there is here. */
	private static Kind findSafely(BlockState state) {
		try {
			return find(state);
		} catch (RuntimeException failure) {
			LOG.warn("Far away, {} is only a guess", state, failure);
			return new Kind(state.canOcclude() ? Substance.SOLID : Substance.NOTHING, usual(state), 0);
		}
	}

	private static Kind find(BlockState state) {
		if (state.isAir()) {
			return new Kind(Substance.NOTHING, usual(state), 0);
		}
		var own = ofBlock(state);
		int plant = own == Substance.NOTHING ? plant(state) : 0;
		var fluid = state.getFluidState();
		// Whether the liquid around a block is what can be seen
		if (fluid.isEmpty() || own != Substance.NOTHING && own != Substance.COVER) {
			return new Kind(own, usual(state), plant);
		}
		var whole = whole(fluid);
		return new Kind(whole.is(Blocks.LAVA) ? Substance.SOLID : Substance.CLEAR, Block.getId(whole), plant);
	}

	private static int usual(BlockState state) {
		return Block.getId(state.getBlock().defaultBlockState());
	}

	/** @param state of a block that is {@link Substance#NOTHING} by itself */
	private static int plant(BlockState state) {
		var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (state.getRenderShape() != RenderShape.MODEL || shape.isEmpty()) {
			return 0;
		}
		var box = shape.bounds();
		if (box.getYsize() * Math.max(box.getXsize(), box.getZsize()) < LEAST_UPRIGHT) {
			return 0;
		}
		return state.getBlock() instanceof VineBlock ? Block.getId(state) : usual(state);
	}

	/** @return a whole block of it, whatever its height */
	static BlockState whole(FluidState fluid) {
		return (fluid.getType() instanceof FlowingFluid flowing ? flowing.getSource(false) : fluid).createLegacyBlock();
	}

	private static Substance ofBlock(BlockState state) {
		var block = state.getBlock();
		if (block instanceof LiquidBlock || state.getRenderShape() == RenderShape.INVISIBLE) {
			return Substance.NOTHING;
		}
		var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (shape.isEmpty()) {
			return Substance.NOTHING;
		}
		boolean collides = !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
		if (volume(shape) >= LEAST_FILLED) {
			if (state.canOcclude()) {
				return Substance.SOLID;
			}
			if (block instanceof HalfTransparentBlock) {
				// Panes and frames of plain glass are mostly holes
				return block instanceof TransparentBlock && !(block instanceof StainedGlassBlock) ? Substance.NOTHING : Substance.CLEAR;
			}
			return collides ? Substance.SOLID : Substance.NOTHING;
		}
		var box = shape.bounds();
		boolean isFlat = box.minY <= 0 && box.getXsize() * box.getZsize() >= LEAST_COVERED;
		return isFlat && (collides || block instanceof SnowLayerBlock) ? Substance.COVER : Substance.NOTHING;
	}

	/** @return how much of a block is filled */
	static double volume(VoxelShape shape) {
		return shape.toAabbs().stream().mapToDouble(box -> box.getXsize() * box.getYsize() * box.getZsize()).sum();
	}
}
