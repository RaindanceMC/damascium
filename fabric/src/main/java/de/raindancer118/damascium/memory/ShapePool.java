package de.raindancer118.damascium.memory;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.SliceShape;
import net.minecraft.world.phys.shapes.SubShape;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Every block state works out its shapes on its own, and most come out the same. Of equal ones only the first is kept. Shapes
 * never change, so nobody can tell the difference.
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

	private record Answers(boolean solidRender, boolean skylight, int lightBlock, List<Integer> occlusion, int collision, boolean large, boolean full, int sturdy) {
	}

	private static final Map<Object, VoxelShape> SHAPES = new ConcurrentHashMap<>();
	private static final Map<Answers, Cache> CACHES = new ConcurrentHashMap<>();
	private static final Map<VoxelShape, Integer> NUMBERS = new ConcurrentHashMap<>();
	private static final AtomicInteger NEXT = new AtomicInteger();

	private ShapePool() {
	}

	public static VoxelShape intern(VoxelShape shape) {
		if (shape instanceof SliceShape slice && slice.shape instanceof SubShape part) {
			var whole = intern(slice.delegate);
			int at = slice.axis.choose(part.startX, part.startY, part.startZ);
			return SHAPES.computeIfAbsent(new Slice(whole, slice.axis, at), key -> whole == slice.delegate ? slice : new SliceShape(whole, slice.axis, at));
		}
		if ((shape instanceof ArrayVoxelShape || shape instanceof CubeVoxelShape) && shape.shape instanceof BitSetDiscreteVoxelShape bits) {
			return SHAPES.computeIfAbsent(new Content(shape.getClass(), numbers(shape, bits)), key -> shape);
		}
		return shape;
	}

	private static long[] numbers(VoxelShape shape, BitSetDiscreteVoxelShape bits) {
		var words = bits.storage.toLongArray();
		var all = new long[9 + bits.getXSize() + bits.getYSize() + bits.getZSize() + 3 + words.length];
		int at = 0;
		for (int bound : new int[]{bits.getXSize(), bits.getYSize(), bits.getZSize(), bits.xMin, bits.yMin, bits.zMin, bits.xMax, bits.yMax, bits.zMax}) {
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

	/** One of the caches with the same answers. */
	public static Cache intern(Cache cache) {
		if (cache.occlusionShapes != null) {
			for (int i = 0; i < cache.occlusionShapes.length; i++) {
				cache.occlusionShapes[i] = intern(cache.occlusionShapes[i]);
			}
		}
		cache.collisionShape = intern(cache.collisionShape);
		int sturdy = 0;
		for (int i = 0; i < cache.faceSturdy.length; i++) {
			sturdy |= cache.faceSturdy[i] ? 1 << i : 0;
		}
		if (cache.faceSturdy.length > Integer.SIZE) {
			return cache;
		}
		var occlusion = cache.occlusionShapes == null ? null : Arrays.stream(cache.occlusionShapes).map(ShapePool::number).toList();
		return CACHES.computeIfAbsent(new Answers(cache.solidRender, cache.propagatesSkylightDown, cache.lightBlock, occlusion, number(cache.collisionShape),
			cache.largeCollisionShape, cache.isCollisionShapeFullBlock, sturdy), key -> cache);
	}

	/** Shapes do not override equals, so this tells them apart by identity. */
	private static int number(VoxelShape shape) {
		return NUMBERS.computeIfAbsent(shape, key -> NEXT.getAndIncrement());
	}

	/** Forgets which shapes there are. They stay with the states that use them. */
	public static void clear() {
		SHAPES.clear();
		CACHES.clear();
		NUMBERS.clear();
	}
}
