package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What a block state is like for light and moving things, as bits. Asking for shapes and comparing them takes far longer.
 * The bits of all states in a palette together say what a whole section cannot contain.
 */
public final class BlockKinds {
	/** The lowest six bits: light finds nothing in its way on this side, see {@link #opens}. */
	static final int OPEN = 1;
	/** Takes light away from the sky wherever it stands. */
	static final int DIMS = 1 << 6;
	/** Its shape and its light depend on the place, so the other bits about light say nothing. */
	static final int PLACED = 1 << 7;
	/** Something may collide with it. */
	static final int HARD = 1 << 8;
	/** A full block for everyone who collides with it. */
	static final int CUBE = 1 << 9;
	/** Reaches into the block next to it, nobody knows into which one. */
	static final int LARGE = 1 << 10;
	/** The only block that may reach further than that. */
	static final int PISTON = 1 << 11;
	static final int FLUID = 1 << 12;
	/** Reaches into the block above it and into no other one, wherever it stands: fences and walls. */
	static final int TALL = 1 << 13;
	/** Does something when a random tick hits it, or its water or lava does. */
	static final int RESTLESS = 1 << 14;
	private static final int KNOWN = 1 << 31;
	private static final int EVERYTHING = -1;
	/** Larger palettes are the one of the whole game. */
	private static final int LARGEST = 256;
	private static final Class<?>[] SHAPE = {BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class};

	/** Damascium has a mixin for each of them, so it knows everything others do in there. */
	private static final Set<Class<?>> WATCHED = Set.of(BlockBehaviour.BlockStateBase.class, BlockBehaviour.class, Block.class,
			CrossCollisionBlock.class, FenceBlock.class, FenceGateBlock.class, WallBlock.class);

	/** Mods that let players walk through walls do it there, and then no shape is known before somebody asks. */
	private static final boolean CHANGED = Stream
			.of(BlockState.class, BlockBehaviour.BlockStateBase.class, BlockBehaviour.class, Block.class).anyMatch(BlockKinds::isChanged);

	/** Their collision shape only depends on the state. */
	private static final Set<Class<?>> STEADY = Set.of(Block.class, CrossCollisionBlock.class, FenceBlock.class, FenceGateBlock.class,
			WallBlock.class);

	/**
	 * Whether neither the place nor the entity matters for how a block collides. Found by the signature, the names differ between
	 * development and game.
	 */
	private static final ClassValue<Boolean> IS_STEADY = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> block) {
			try {
				for (var type = block; type != BlockBehaviour.class; type = type.getSuperclass()) {
					if (isChanged(type)
							|| !STEADY.contains(type) && Arrays.stream(type.getDeclaredMethods()).anyMatch(BlockKinds::isShape)) {
						return false;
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

	/**
	 * What a section had in its palette the last time somebody asked. One object, so threads never see half of it.
	 *
	 * @param each the kinds of the blocks by their number in the palette. Nothing if there are too many
	 */
	public record Seen(Palette<BlockState> palette, int size, int[] each, int kinds) {
		private static final Seen TOO_MANY = new Seen(null, 0, new int[0], EVERYTHING);
	}

	public interface SectionHolder {
		Seen damascium$seen();

		void damascium$seen(Seen seen);
	}

	private BlockKinds() {}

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
		return look(section, section.getStates().data.palette()).kinds;
	}

	/**
	 * @return true if nothing happens when a random tick hits the block at this place in the section. See docs/proof/world.md, theorem 23
	 */
	public static boolean isCalm(LevelChunkSection section, int x, int y, int z) {
		var data = section.getStates().data;
		var each = look(section, data.palette()).each;
		int block = data.storage().get(y << 8 | z << 4 | x);
		return block < each.length && (each[block] & RESTLESS) == 0;
	}

	static Seen look(LevelChunkSection section, Palette<BlockState> palette) {
		int size = palette.getSize();
		if (size > LARGEST) {
			return Seen.TOO_MANY;
		}
		if ((Object) section instanceof SectionHolder holder) {
			var seen = holder.damascium$seen();
			if (seen == null || seen.palette != palette || seen.size != size) {
				seen = look(palette, size);
				holder.damascium$seen(seen);
			}
			return seen;
		}
		return look(palette, size);
	}

	private static Seen look(Palette<BlockState> palette, int size) {
		var each = new int[size];
		int all = 0;
		for (int i = 0; i < size; i++) {
			all |= each[i] = of(palette.valueFor(i));
		}
		return new Seen(palette, size, each, all);
	}

	/** @return true if neither the shape nor the block itself keeps light from passing this side */
	static boolean opens(int kinds, Direction side) {
		return (kinds >> side.ordinal() & OPEN) != 0;
	}

	/** @return true if a mixin of somebody else may have a say in the shape for a certain place or entity */
	static boolean isChanged(Class<?> type) {
		return ForeignMixins.isIn(type, BlockKinds::isAboutShapes)
				|| WATCHED.contains(type) && Arrays.stream(type.getDeclaredMethods())
						.anyMatch(method -> method.getReturnType() == VoxelShape.class && ForeignMixins.isChanged(type, method.getName()));
	}

	private static boolean isShape(Method method) {
		return method.getReturnType() == VoxelShape.class && Arrays.equals(method.getParameterTypes(), SHAPE);
	}

	private static boolean isAboutShapes(Method handler) {
		var parameters = Arrays.asList(handler.getGenericParameterTypes());
		// Without its type nobody knows what a handler returns
		return handler.getReturnType() == VoxelShape.class || parameters.contains(CollisionContext.class)
				|| parameters.contains(CallbackInfoReturnable.class)
				|| handler.toGenericString().contains(CallbackInfoReturnable.class.getName() + "<" + VoxelShape.class.getName() + ">");
	}

	/** @param changed whether another mod may give any block another shape, even air */
	static int find(BlockState state, boolean changed) {
		int kinds = KNOWN | VersionedQuestions.light(state);
		var block = state.getBlock();
		if (!changed && IS_STEADY.get(block.getClass())) {
			var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			if (!shape.isEmpty()) {
				kinds |= shape == Shapes.block() ? HARD | CUBE
						: state.hasLargeCollisionShape() ? HARD | (staysInColumn(shape) ? TALL : LARGE) : HARD;
			}
		} else {
			kinds |= (changed || block.getClass() != AirBlock.class ? HARD : 0) | (state.hasLargeCollisionShape() ? LARGE : 0);
		}
		if (state.is(Blocks.MOVING_PISTON)) {
			kinds |= PISTON;
		}
		if (!state.getFluidState().isEmpty()) {
			kinds |= FLUID;
		}
		if (state.isRandomlyTicking() || state.getFluidState().isRandomlyTicking()) {
			kinds |= RESTLESS;
		}
		return kinds;
	}

	private static boolean staysInColumn(VoxelShape shape) {
		return shape.min(Direction.Axis.X) >= 0.0 && shape.max(Direction.Axis.X) <= 1.0 && shape.min(Direction.Axis.Z) >= 0.0
				&& shape.max(Direction.Axis.Z) <= 1.0
				&& shape.min(Direction.Axis.Y) >= 0.0;
	}
}
