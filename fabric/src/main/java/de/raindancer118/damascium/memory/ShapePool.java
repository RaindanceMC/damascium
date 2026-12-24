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
 * Every block state works out its shapes on its own, and most come out the same. Of equal ones only the first is kept. Shapes
 * never change, so nobody can tell the difference. docs/proof/start.md, theorem 9.
 */
public final class ShapePool {
	/** Of the same class, because a cube looks up its grid in another way than a list of coordinates. */
	private record Content(Class<?> kind, long[] numbers) {
		@Override
		public boolean equals(Object other) {
			return other instanceof Content content && kind == content.kind && Arrays.equals(numbers, content.numbers);
		}

		@Override
		public int hashCode() {
			return Arrays.hashCode(numbers) * 31 + kind.hashCode();
		}
	}

	/** Compares by identity, which is enough for a shape from the pool. */
	private record Slice(int whole, VoxelShape of, Direction.Axis axis, int at) {
		Slice(VoxelShape of, Direction.Axis axis, int at) {
			this(System.identityHashCode(of), of, axis, at);
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Slice slice && of == slice.of && axis == slice.axis && at == slice.at;
		}

		@Override
		public int hashCode() {
			return (whole * 31 + axis.ordinal()) * 31 + at;
		}
	}

	private static final Map<Object, VoxelShape> SHAPES = new ConcurrentHashMap<>();
	private static final Map<VoxelShape, Integer> NUMBERS = new ConcurrentHashMap<>();
	private static final AtomicInteger NEXT = new AtomicInteger();

	private ShapePool() {}

	public static VoxelShape intern(VoxelShape shape) {
		// Minecraft asks for these two by identity, so nothing takes their place and they take nobody's
		if (shape == Shapes.empty() || shape == Shapes.block()) {
			return shape;
		}
		var kind = shape.getClass();
		if (kind == SliceShape.class && shape.shape.getClass() == SubShape.class) {
			var slice = (SliceShape) shape;
			var part = (SubShape) shape.shape;
			var whole = intern(slice.delegate);
			int at = slice.axis.choose(part.startX, part.startY, part.startZ);
			return SHAPES.computeIfAbsent(new Slice(whole, slice.axis, at),
					key -> whole == slice.delegate ? slice : new SliceShape(whole, slice.axis, at));
		}
		if ((kind == ArrayVoxelShape.class || kind == CubeVoxelShape.class) && shape.shape.getClass() == BitSetDiscreteVoxelShape.class) {
			return SHAPES.computeIfAbsent(new Content(kind, numbers(shape, (BitSetDiscreteVoxelShape) shape.shape)), key -> shape);
		}
		return shape;
	}

	private static long[] numbers(VoxelShape shape, BitSetDiscreteVoxelShape bits) {
		var words = bits.storage.toLongArray();
		var all = new long[9 + bits.getXSize() + bits.getYSize() + bits.getZSize() + 3 + words.length];
		int at = 0;
		for (int bound : new int[] {bits.getXSize(), bits.getYSize(), bits.getZSize(), bits.xMin, bits.yMin, bits.zMin, bits.xMax,
			bits.yMax, bits.zMax}) {
			all[at++] = bound;
		}
		for (var axis : Direction.Axis.VALUES) {
			var coordinates = shape.getCoords(axis);
			for (int i = 0; i < coordinates.size(); i++) {
				all[at++] = Double.doubleToRawLongBits(coordinates.getDouble(i));
			}
		}
		System.arraycopy(words, 0, all, at, words.length);
		return all;
	}

	/** Shapes do not override equals, so this tells them apart by identity. */
	static int number(VoxelShape shape) {
		return NUMBERS.computeIfAbsent(shape, key -> NEXT.getAndIncrement());
	}

	/** Forgets which shapes there are. They stay with the states that use them. */
	public static void clear() {
		SHAPES.clear();
		NUMBERS.clear();
	}
}
