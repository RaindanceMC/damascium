package de.raindancer118.damascium.world;

import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/**
 * What a block state is like for light and moving things, as bits. Asking for shapes and comparing them takes far longer.
 * The bits of all states in a palette together say what a whole section cannot contain.
 */
public final class Kinds {
	/** The lowest six bits: light finds nothing in its way on this side, see {@link #opens}. */
	private static final int OPEN = 1;
	/** Takes light away from the sky wherever it stands. */
	static final int DIMS = 1 << 6;
	/** Its shape and its light depend on the place, so the other bits about light say nothing. */
	static final int PLACED = 1 << 7;
	/** Something may collide with it. */
	static final int HARD = 1 << 8;
	/** A full block for everyone who collides with it. */
	static final int CUBE = 1 << 9;
	/** Reaches into the block next to it. */
	static final int LARGE = 1 << 10;
	/** The only block that may reach further than that. */
	static final int PISTON = 1 << 11;
	static final int FLUID = 1 << 12;
	private static final int KNOWN = 1 << 31;
	private static final int EVERYTHING = -1;
	/** Larger palettes are the one of the whole game. */
	private static final int LARGEST = 256;
	private static final Direction[] DIRECTIONS = Direction.values();

	/** Mods that let players walk through walls do it there, and then no shape is known before somebody asks. */
	private static final boolean CHANGED = isChanged(BlockBehaviour.BlockStateBase.class) || isChanged(BlockBehaviour.class) || isChanged(Block.class);

	/** Whether the class of a block leaves all shapes to Block. Found by the signature, the names differ between development and game. */
	private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> block) {
			try {
				for (var type = block; type != Block.class && type != BlockBehaviour.class; type = type.getSuperclass()) {
					for (var method : type.getDeclaredMethods()) {
						var parameters = method.getParameterTypes();
						if (method.getReturnType() == VoxelShape.class && parameters.length == 4 && parameters[0] == BlockState.class && parameters[1] == BlockGetter.class
							&& parameters[2] == BlockPos.class && parameters[3] == CollisionContext.class) {
							return false;
						}
					}
				}
				return true;
			} catch (LinkageError incomplete) {
				return false;
			}
		}
	};

	public interface Holder {
		/** Zero if nobody has asked yet. */
		int damascium$kinds();

		void damascium$kinds(int kinds);
	}

	/** What a section had in its palette the last time somebody asked. One object, so threads never see half of it. */
	public record Seen(Palette<BlockState> palette, int size, int kinds) {
	}

	public interface SectionHolder {
		Seen damascium$seen();

		void damascium$seen(Seen seen);
	}

	private Kinds() {
	}

	static int of(BlockState state) {
		if ((Object) state instanceof Holder holder) {
			int known = holder.damascium$kinds();
			if (known == 0) {
				known = find(state, CHANGED);
				holder.damascium$kinds(known);
			}
			return known;
		}
		return find(state, CHANGED);
	}

	/** @return the kinds of all blocks in there, and maybe of some that are gone. What is missing is certainly not there. */
	static int in(LevelChunkSection section) {
		var palette = section.getStates().data.palette();
		int size = palette.getSize();
		if (size > LARGEST) {
			return EVERYTHING;
		}
		if ((Object) section instanceof SectionHolder holder) {
			var seen = holder.damascium$seen();
			if (seen == null || seen.palette != palette || seen.size != size) {
				seen = new Seen(palette, size, all(palette, size));
				holder.damascium$seen(seen);
			}
			return seen.kinds;
		}
		return all(palette, size);
	}

	private static int all(Palette<BlockState> palette, int size) {
		int all = 0;
		for (int i = 0; i < size; i++) {
			all |= of(palette.valueFor(i));
		}
		return all;
	}

	/** @return true if neither the shape nor the block itself keeps light from passing this side */
	static boolean opens(int kinds, Direction side) {
		return (kinds >> side.ordinal() & OPEN) != 0;
	}

	/** @return true if a mixin of somebody else may have a say in the shape for a certain place or entity */
	static boolean isChanged(Class<?> type) {
		try {
			return Arrays.stream(type.getDeclaredMethods()).anyMatch(method -> method.isAnnotationPresent(MixinMerged.class) && isAboutShapes(method));
		} catch (LinkageError incomplete) {
			return true;
		}
	}

	private static boolean isAboutShapes(Method handler) {
		var parameters = handler.getParameterTypes();
		return Arrays.asList(parameters).contains(CollisionContext.class)
			|| handler.getReturnType() == VoxelShape.class && parameters.length > 0 && parameters[0] == VoxelShape.class
			|| handler.toGenericString().contains(CallbackInfoReturnable.class.getName() + "<" + VoxelShape.class.getName() + ">");
	}

	/** @param changed whether another mod may give any block another shape, even air */
	static int find(BlockState state, boolean changed) {
		int kinds = KNOWN;
		var block = state.getBlock();
		if (block.hasDynamicShape() || state.cache == null) {
			kinds |= PLACED;
		} else {
			if (state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) != 0) {
				kinds |= DIMS;
			}
			boolean shaped = state.canOcclude() && state.useShapeForLightOcclusion();
			for (var side : DIRECTIONS) {
				if (!shaped || state.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side).isEmpty()) {
					kinds |= OPEN << side.ordinal();
				}
			}
		}
		if (changed) {
			kinds |= HARD;
		} else if (PLAIN.get(block.getClass())) {
			var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			kinds |= shape == Shapes.block() ? HARD | CUBE : shape.isEmpty() ? 0 : HARD;
		} else if (block.getClass() != AirBlock.class) {
			kinds |= HARD;
		}
		if (state.hasLargeCollisionShape()) {
			kinds |= LARGE;
		}
		if (state.is(Blocks.MOVING_PISTON)) {
			kinds |= PISTON;
		}
		if (!state.getFluidState().isEmpty()) {
			kinds |= FLUID;
		}
		return kinds;
	}
}
