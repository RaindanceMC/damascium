package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Asks every state of the game what it kept, and works the same out again. */
class BlockCachesTest {
	private static final BlockPos POS = BlockPos.ZERO;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everyStateStillGetsTheSameAnswers() throws ReflectiveOperationException {
		var occlusionShape = BlockBehaviour.class.getDeclaredMethod("getOcclusionShape", BlockState.class);
		occlusionShape.setAccessible(true);
		Set<Object> shapes = Collections.newSetFromMap(new IdentityHashMap<>()),
				caches = Collections.newSetFromMap(new IdentityHashMap<>());
		var random = new Random(1);
		int states = 0;
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			states++;
			var occlusion = state.canOcclude() ? (VoxelShape) occlusionShape.invoke(state.getBlock(), state) : Shapes.empty();
			ShapePoolTest.same(occlusion, state.getOcclusionShape(), random);
			assertEquals(Block.isShapeFullBlock(occlusion), state.isSolidRender(), state::toString);
			shapes.add(state.getOcclusionShape());
			for (var side : Direction.values()) {
				var expected = occlusion.isEmpty() ? Shapes.empty()
						: state.isSolidRender() ? Shapes.block() : FaceShapes.kept(occlusion.getFaceShape(side));
				ShapePoolTest.same(expected, state.getFaceOcclusionShape(side), random);
				shapes.add(state.getFaceOcclusionShape(side));
				for (var type : SupportType.values()) {
					assertEquals(type.isSupporting(state, EmptyBlockGetter.INSTANCE, POS, side),
							state.isFaceSturdy(EmptyBlockGetter.INSTANCE, POS, side, type), state::toString);
				}
			}
			assertEquals(state.getBlock().hasDynamicShape(), state.cache == null);
			if (state.cache == null) {
				continue;
			}
			var collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, POS, CollisionContext.empty());
			ShapePoolTest.same(collision, state.cache.collisionShape, random);
			assertSame(state.cache.collisionShape, state.getCollisionShape(EmptyBlockGetter.INSTANCE, POS));
			assertEquals(Block.isShapeFullBlock(collision), state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, POS));
			boolean large = false;
			for (var axis : Direction.Axis.values()) {
				large |= collision.min(axis) < 0 || collision.max(axis) > 1;
			}
			assertEquals(large, state.hasLargeCollisionShape(), state::toString);
			shapes.add(state.cache.collisionShape);
			caches.add(state.cache);
		}
		System.out.println(states + " states, " + caches.size() + " caches, " + shapes.size() + " shapes");
		assertTrue(states > 25_000 && caches.size() < states / 5 && shapes.size() < states / 5);
	}
}
