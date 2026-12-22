package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ShapePoolTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everyStateStillGetsTheSameAnswers() {
		var shapes = Collections.<VoxelShape>newSetFromMap(new IdentityHashMap<>());
		var caches = Collections.<Cache>newSetFromMap(new IdentityHashMap<>());
		var random = new Random(1);
		int states = 0;
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			if (state.cache == null) {
				continue;
			}
			states++;
			var own = new Cache(state);
			var pooled = ShapePool.intern(new Cache(state));
			caches.add(pooled);
			assertEquals(own.solidRender, pooled.solidRender);
			assertEquals(own.propagatesSkylightDown, pooled.propagatesSkylightDown);
			assertEquals(own.lightBlock, pooled.lightBlock);
			assertEquals(own.largeCollisionShape, pooled.largeCollisionShape);
			assertEquals(own.isCollisionShapeFullBlock, pooled.isCollisionShapeFullBlock);
			for (var side : Direction.values()) {
				for (var type : SupportType.values()) {
					assertEquals(own.isFaceSturdy(side, type), pooled.isFaceSturdy(side, type));
				}
				if (own.occlusionShapes != null) {
					same(own.occlusionShapes[side.ordinal()], pooled.occlusionShapes[side.ordinal()], random);
					shapes.add(pooled.occlusionShapes[side.ordinal()]);
				}
			}
			same(own.collisionShape, pooled.collisionShape, random);
			shapes.add(pooled.collisionShape);
		}
		System.out.println(states + " states, " + caches.size() + " caches, " + shapes.size() + " shapes");
		assertTrue(caches.size() < states / 5);
	}

	private static void same(VoxelShape expected, VoxelShape actual, Random random) {
		assertSame(expected.getClass(), actual.getClass());
		assertEquals(expected == Shapes.empty(), actual == Shapes.empty());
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
		assertSame(ShapePool.intern(Shapes.getFaceShape(Block.box(0, 0, 0, 16, 8, 16), Direction.DOWN)),
			ShapePool.intern(Shapes.getFaceShape(Block.box(0, 0, 0, 16, 8, 16), Direction.DOWN)));
	}
}
