package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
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
 * Summarizes in one bit mask per block state what light, collisions and random ticks have to know about it. Asking for shapes and comparing
 * them takes far longer. The bits of all states in a palette together say what a whole section cannot contain. The paragraph "Kinds" and
 * the lemma "sections" of docs/proof/world.md say why the bits are reliable.
 */
public final class BlockKinds {
	/** The lowest six bits, one for each side: no shape of this block stops light there, see {@link #isOpen}. */
	static final int OPEN = 1;
	/** Takes light away from the sky wherever it stands. */
	static final int DIMS_LIGHT = 1 << 6;
	/** Shape and light depend on the position, so the other bits about light say nothing. */
	static final int DEPENDS_ON_PLACE = 1 << 7;
	/** Something may collide with it. */
	static final int COLLIDES = 1 << 8;
	/** A full cube for everyone who collides with it. */
	static final int FULL_CUBE = 1 << 9;
	/** Reaches into a neighboring block, and nobody knows into which one. */
	static final int LARGE = 1 << 10;
	/** The only block that may reach further than {@link #LARGE} ones. */
	static final int MOVING_PISTON = 1 << 11;
	static final int FLUID = 1 << 12;
	/** Reaches into the block above and into no other one, wherever it stands: fences and walls. */
	static final int TALL = 1 << 13;
	/** The block or its fluid reacts to random ticks. */
	static final int TICKS_RANDOMLY = 1 << 14;
	/** Gives off particles or sounds, apart from those of its fluid. */
	static final int STIRS = 1 << 15;
	/** Set in every computed mask, so that zero means "not computed yet". */
	private static final int COMPUTED = 1 << 31;
	private static final int ALL_KINDS = -1;

	/** Larger palettes are the global one. */
	private static final int MAX_PALETTE_SIZE = 256;
	private static final Class<?>[] SHAPE_PARAMETERS = {BlockState.class, BlockGetter.class, BlockPos.class, CollisionContext.class};

	/** Damascium has a mixin for each of these classes, so {@link ForeignMixins} knows everything that other mods do in there. */
	private static final Set<Class<?>> WATCHED = Set.of(BlockBehaviour.BlockStateBase.class, BlockBehaviour.class, Block.class,
			CrossCollisionBlock.class, FenceBlock.class, FenceGateBlock.class, WallBlock.class);

	/** Mods that let players walk through walls change the shapes in these classes, and then no shape is known in advance. */
	private static final boolean ARE_SHAPES_CHANGED = Stream
			.of(BlockState.class, BlockBehaviour.BlockStateBase.class, BlockBehaviour.class, Block.class)
			.anyMatch(BlockKinds::areShapesChanged);

	/** Classes with shape methods of their own that only look at the state. */
	private static final Set<Class<?>> PLACE_INDEPENDENT = Set.of(Block.class, CrossCollisionBlock.class, FenceBlock.class,
			FenceGateBlock.class, WallBlock.class);

	/**
	 * Whether neither the position nor the entity matters for how a block collides. Shape methods are found by their signature, because
	 * their names differ between development and game.
	 */
	private static final ClassValue<Boolean> IS_PLACE_INDEPENDENT = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> block) {
			try {
				for (var type = block; type != BlockBehaviour.class; type = type.getSuperclass()) {
					if (areShapesChanged(type) || !PLACE_INDEPENDENT.contains(type)
							&& Arrays.stream(type.getDeclaredMethods()).anyMatch(BlockKinds::isShapeMethod)) {
						return false;
					}
				}
				return true;
			} catch (LinkageError incomplete) {
				return false;
			}
		}
	};

	private static final Class<?>[] STIR_PARAMETERS = {BlockState.class, Level.class, BlockPos.class, RandomSource.class};

	/** Whether {@code Block.animateTick} does something, which nothing in Minecraft tells. Found by its signature as well. */
	private static final ClassValue<Boolean> STIRS_BY_CLASS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> block) {
			try {
				for (var type = block; type != Block.class; type = type.getSuperclass()) {
					if (Arrays.stream(type.getDeclaredMethods()).anyMatch(BlockKinds::isStirMethod)) {
						return true;
					}
				}
				return Arrays.stream(Block.class.getDeclaredMethods())
						.anyMatch(method -> isStirMethod(method) && ForeignMixins.isChanged(Block.class, method.getName()));
			} catch (LinkageError incomplete) {
				return true;
			}
		}
	};

	/** Implemented by {@code BlockState}. */
	public interface Holder {
		/** @return zero if the kinds have not been computed yet */
		int damascium$kinds();

		void damascium$setKinds(int kinds);
	}

	/** Implemented by {@code LevelChunkSection}. */
	public interface SectionHolder {
		PaletteKinds damascium$paletteKinds();

		void damascium$setPaletteKinds(PaletteKinds kinds);
	}

	/**
	 * What a section had in its palette the last time somebody asked. Immutable, so that threads never see half of an update.
	 *
	 * @param byIndex the kinds of the blocks by their index in the palette, empty if there are too many
	 * @param union the kinds of all of them together
	 */
	public record PaletteKinds(Palette<BlockState> palette, int size, int[] byIndex, int union) {
		private static final PaletteKinds UNKNOWN = new PaletteKinds(null, 0, new int[0], ALL_KINDS);
	}

	private BlockKinds() {}

	static int of(BlockState state) {
		if ((Object) state instanceof Holder holder) {
			int kinds = holder.damascium$kinds();
			if (kinds == 0) {
				kinds = compute(state, ARE_SHAPES_CHANGED);
				holder.damascium$setKinds(kinds);
			}
			return kinds;
		}
		return compute(state, ARE_SHAPES_CHANGED);
	}

	/** @return the kinds of all blocks in the section, and maybe of some that are gone. A missing bit is certainly not there. */
	static int inSection(LevelChunkSection section) {
		return ofPalette(section, section.getStates().data.palette()).union;
	}

	/** @return true if a random tick does nothing to the block at this place in the section. Theorem 23 of docs/proof/world.md */
	public static boolean ignoresRandomTicks(LevelChunkSection section, int x, int y, int z) {
		var data = section.getStates().data;
		var kinds = ofPalette(section, data.palette()).byIndex;
		int index = data.storage().get(y << 8 | z << 4 | x);
		return index < kinds.length && (kinds[index] & TICKS_RANDOMLY) == 0;
	}

	/** @return false if neither the block at this place in the section nor its fluid gives off particles or sounds */
	static boolean mayStir(LevelChunkSection section, int x, int y, int z) {
		var data = section.getStates().data;
		var kinds = ofPalette(section, data.palette());
		if ((kinds.union & (STIRS | FLUID)) == 0) {
			return false;
		}
		int index = data.storage().get(y << 8 | z << 4 | x);
		return index >= kinds.byIndex.length || (kinds.byIndex[index] & (STIRS | FLUID)) != 0;
	}

	/** @param palette the one that the section has right now */
	static PaletteKinds ofPalette(LevelChunkSection section, Palette<BlockState> palette) {
		int size = palette.getSize();
		if (size > MAX_PALETTE_SIZE) {
			return PaletteKinds.UNKNOWN;
		}
		if ((Object) section instanceof SectionHolder holder) {
			var kinds = holder.damascium$paletteKinds();
			if (kinds == null || kinds.palette != palette || kinds.size != size) {
				kinds = computePalette(palette, size);
				holder.damascium$setPaletteKinds(kinds);
			}
			return kinds;
		}
		return computePalette(palette, size);
	}

	private static PaletteKinds computePalette(Palette<BlockState> palette, int size) {
		var byIndex = new int[size];
		int union = 0;
		for (int i = 0; i < size; i++) {
			byIndex[i] = of(palette.valueFor(i));
			union |= byIndex[i];
		}
		return new PaletteKinds(palette, size, byIndex, union);
	}

	/** @return true if the shape of the block does not keep light from passing this side */
	static boolean isOpen(int kinds, Direction side) {
		return (kinds >> side.ordinal() & OPEN) != 0;
	}

	/** @param shapesChanged whether another mod may give any block another shape, even air */
	static int compute(BlockState state, boolean shapesChanged) {
		int kinds = COMPUTED | VersionedQuestions.lightKinds(state) | collisionKinds(state, shapesChanged);
		if (state.is(Blocks.MOVING_PISTON)) {
			kinds |= MOVING_PISTON;
		}
		if (!state.getFluidState().isEmpty()) {
			kinds |= FLUID;
		}
		if (state.isRandomlyTicking() || state.getFluidState().isRandomlyTicking()) {
			kinds |= TICKS_RANDOMLY;
		}
		if (STIRS_BY_CLASS.get(state.getBlock().getClass())) {
			kinds |= STIRS;
		}
		return kinds;
	}

	private static int collisionKinds(BlockState state, boolean shapesChanged) {
		var block = state.getBlock();
		if (shapesChanged || !IS_PLACE_INDEPENDENT.get(block.getClass())) {
			boolean mayCollide = shapesChanged || block.getClass() != AirBlock.class;
			return (mayCollide ? COLLIDES : 0) | (state.hasLargeCollisionShape() ? LARGE : 0);
		}
		var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		if (shape.isEmpty()) {
			return 0;
		}
		if (shape == Shapes.block()) {
			return COLLIDES | FULL_CUBE;
		}
		if (state.hasLargeCollisionShape()) {
			return COLLIDES | (reachesOnlyUp(shape) ? TALL : LARGE);
		}
		return COLLIDES;
	}

	private static boolean reachesOnlyUp(VoxelShape shape) {
		return shape.min(Direction.Axis.X) >= 0.0 && shape.max(Direction.Axis.X) <= 1.0 && shape.min(Direction.Axis.Z) >= 0.0
				&& shape.max(Direction.Axis.Z) <= 1.0 && shape.min(Direction.Axis.Y) >= 0.0;
	}

	/** @return true if a mixin of another mod may change the shape for a certain position or entity */
	static boolean areShapesChanged(Class<?> type) {
		return ForeignMixins.isIn(type, BlockKinds::isAboutShapes)
				|| WATCHED.contains(type) && Arrays.stream(type.getDeclaredMethods())
						.anyMatch(method -> method.getReturnType() == VoxelShape.class && ForeignMixins.isChanged(type, method.getName()));
	}

	private static boolean isShapeMethod(Method method) {
		return method.getReturnType() == VoxelShape.class && Arrays.equals(method.getParameterTypes(), SHAPE_PARAMETERS);
	}

	private static boolean isStirMethod(Method method) {
		return method.getReturnType() == void.class && Arrays.equals(method.getParameterTypes(), STIR_PARAMETERS);
	}

	private static boolean isAboutShapes(Method handler) {
		var parameters = Arrays.asList(handler.getGenericParameterTypes());
		// A raw CallbackInfoReturnable does not say what the handler returns, so it counts as well
		return handler.getReturnType() == VoxelShape.class || parameters.contains(CollisionContext.class)
				|| parameters.contains(CallbackInfoReturnable.class)
				|| handler.toGenericString().contains(CallbackInfoReturnable.class.getName() + "<" + VoxelShape.class.getName() + ">");
	}
}
