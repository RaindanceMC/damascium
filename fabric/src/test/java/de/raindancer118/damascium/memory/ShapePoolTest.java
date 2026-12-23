package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.SliceShape;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ShapePoolTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Whether both answer the same to every question. */
	static void same(VoxelShape expected, VoxelShape actual, Random random) {
		assertSame(expected.getClass(), actual.getClass());
		assertEquals(expected == Shapes.empty(), actual == Shapes.empty());
		assertEquals(expected == Shapes.block(), actual == Shapes.block());
		assertEquals(expected.isEmpty(), actual.isEmpty());
		assertEquals(expected.toAabbs(), actual.toAabbs());
		for (var axis : Direction.Axis.values()) {
			assertEquals(expected.getCoords(axis), actual.getCoords(axis));
			assertEquals(expected.min(axis), actual.min(axis));
			assertEquals(expected.max(axis), actual.max(axis));
			double a = random.nextDouble(), b = random.nextDouble();
			assertEquals(expected.min(axis, a, b), actual.min(axis, a, b));
			assertEquals(expected.max(axis, a, b), actual.max(axis, a, b));
		}
		for (var side : Direction.values()) {
			assertEquals(boxes(expected.getFaceShape(side)), boxes(actual.getFaceShape(side)));
		}
	}

	/** Minecraft cuts beside shapes that do not reach the edge, and then fails to list their boxes. */
	private static Object boxes(VoxelShape shape) {
		try {
			return shape.toAabbs();
		} catch (IndexOutOfBoundsException beside) {
			return beside.getMessage();
		}
	}

	@Test
	void equalShapesBecomeOne() {
		var one = Block.box(1, 2, 3, 4, 5, 6);
		var two = Block.box(1, 2, 3, 4, 5, 6);
		assertNotSame(one, two);
		assertSame(ShapePool.intern(one), ShapePool.intern(two));
		assertNotSame(ShapePool.intern(one), ShapePool.intern(Block.box(1, 2, 3, 4, 5, 7)));
		assertSame(ShapePool.intern(Block.box(0, 0, 0, 16, 8, 16).getFaceShape(Direction.DOWN)), ShapePool.intern(Block.box(0, 0, 0, 16, 8, 16).getFaceShape(Direction.DOWN)));
	}

	/** Whatever another mod adds to a shape, nobody here knows it. */
	@Test
	void shapesOfOthersStay() {
		var shape = Shapes.box(0.1, 0.2, 0.3, 0.4, 0.5, 0.6);
		assertSame(ArrayVoxelShape.class, shape.getClass());
		var own = ShapePool.intern(shape);
		var other = new ArrayVoxelShape(shape.shape, shape.getCoords(Direction.Axis.X).toDoubleArray(), shape.getCoords(Direction.Axis.Y).toDoubleArray(),
			shape.getCoords(Direction.Axis.Z).toDoubleArray()) {
		};
		assertSame(other, ShapePool.intern(other));
		assertSame(own, ShapePool.intern(own));
	}

	@Test
	void theTwoShapesMinecraftComparesWithStayAlone() {
		var twin = Shapes.joinUnoptimized(new SliceShape(Shapes.block(), Direction.Axis.Y, 0), Shapes.block(), BooleanOp.AND);
		assertTrue(Block.isShapeFullBlock(twin) && twin != Shapes.block() && twin.getClass() == Shapes.block().getClass());
		assertSame(twin, ShapePool.intern(twin));
		assertSame(Shapes.block(), ShapePool.intern(Shapes.block()));
		assertSame(twin, ShapePool.intern(twin));
		assertSame(Shapes.empty(), ShapePool.intern(Shapes.empty()));
	}
}
