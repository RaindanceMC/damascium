package de.raindancer118.damascium.memory;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.SliceShape;
import net.minecraft.world.phys.shapes.SubShape;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Keeps equal shapes only once. Every block state computes its shapes on its own, and most come out the same. Shapes never change, so
 * nobody can tell the difference. Theorem 9 of docs/proof/start.md.
 */
public final class ShapePool {
	/**
	 * Everything that a shape consists of.
	 *
	 * @param kind because a cube looks up its grid in another way than a list of coordinates
	 * @param encoded from {@link #encode}
	 */
	private record Content(Class<?> kind, long[] encoded) {
		@Override
		public boolean equals(Object other) {
			return other instanceof Content content && kind == content.kind && Arrays.equals(encoded, content.encoded);
		}

		@Override
		public int hashCode() {
			return Arrays.hashCode(encoded) * 31 + kind.hashCode();
		}
	}

	/**
	 * What a {@link SliceShape} is made from.
	 *
	 * @param hash of the whole shape
	 * @param whole compared by identity, which is enough for a shape from the pool
	 */
	private record Slice(int hash, VoxelShape whole, Direction.Axis axis, int position) {
		Slice(VoxelShape whole, Direction.Axis axis, int position) {
			this(System.identityHashCode(whole), whole, axis, position);
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Slice slice && whole == slice.whole && axis == slice.axis && position == slice.position;
		}

		@Override
		public int hashCode() {
			return (hash * 31 + axis.ordinal()) * 31 + position;
		}
	}

	/** By {@link Content} or {@link Slice}. */
	private static final Map<Object, VoxelShape> SHAPES = new ConcurrentHashMap<>();
	private static final Map<VoxelShape, Integer> NUMBERS = new ConcurrentHashMap<>();
	private static final AtomicInteger NEXT_NUMBER = new AtomicInteger();

	private ShapePool() {}

	/** @return the first shape that is equal to this one in everything that can be asked */
	public static VoxelShape intern(VoxelShape shape) {
		// Minecraft asks for these two by identity, so nothing takes their place and they take nobody's
		if (shape == Shapes.empty() || shape == Shapes.block()) {
			return shape;
		}
		var kind = shape.getClass();
		if (kind == SliceShape.class && shape.shape.getClass() == SubShape.class) {
			return internSlice((SliceShape) shape);
		}
		if ((kind == ArrayVoxelShape.class || kind == CubeVoxelShape.class) && shape.shape.getClass() == BitSetDiscreteVoxelShape.class) {
			return SHAPES.computeIfAbsent(new Content(kind, encode(shape, (BitSetDiscreteVoxelShape) shape.shape)), key -> shape);
		}
		return shape;
	}

	private static VoxelShape internSlice(SliceShape slice) {
		var part = (SubShape) slice.shape;
		var whole = intern(slice.delegate);
		int position = slice.axis.choose(part.startX, part.startY, part.startZ);
		return SHAPES.computeIfAbsent(new Slice(whole, slice.axis, position),
				key -> whole == slice.delegate ? slice : new SliceShape(whole, slice.axis, position));
	}

	/** @return size and bounds of the grid, the coordinates of its lines, and which cells are full */
	private static long[] encode(VoxelShape shape, BitSetDiscreteVoxelShape grid) {
		int[] bounds = {grid.getXSize(), grid.getYSize(), grid.getZSize(), grid.xMin, grid.yMin, grid.zMin, grid.xMax, grid.yMax,
			grid.zMax};
		var cells = grid.storage.toLongArray();
		// Each axis has one more coordinate than cells
		int coordinateCount = grid.getXSize() + grid.getYSize() + grid.getZSize() + 3;
		var encoded = new long[bounds.length + coordinateCount + cells.length];
		int i = 0;
		for (int bound : bounds) {
			encoded[i++] = bound;
		}
		for (var axis : Direction.Axis.VALUES) {
			var coordinates = shape.getCoords(axis);
			for (int j = 0; j < coordinates.size(); j++) {
				encoded[i++] = Double.doubleToRawLongBits(coordinates.getDouble(j));
			}
		}
		System.arraycopy(cells, 0, encoded, i, cells.length);
		return encoded;
	}

	/** @return a number that no other shape has. Shapes do not override equals, so this tells them apart by identity. */
	static int numberOf(VoxelShape shape) {
		return NUMBERS.computeIfAbsent(shape, key -> NEXT_NUMBER.getAndIncrement());
	}

	/** Forgets which shapes there are. They stay with the states that use them. */
	public static void clear() {
		SHAPES.clear();
		NUMBERS.clear();
	}
}
