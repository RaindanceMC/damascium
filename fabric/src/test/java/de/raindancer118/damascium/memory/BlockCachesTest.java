package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BlockCachesTest {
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
			var pooled = BlockCaches.intern(new Cache(state));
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
					ShapePoolTest.same(own.occlusionShapes[side.ordinal()], pooled.occlusionShapes[side.ordinal()], random);
					shapes.add(pooled.occlusionShapes[side.ordinal()]);
				}
			}
			ShapePoolTest.same(own.collisionShape, pooled.collisionShape, random);
			shapes.add(pooled.collisionShape);
		}
		System.out.println(states + " states, " + caches.size() + " caches, " + shapes.size() + " shapes");
		assertTrue(caches.size() < states / 5);
	}
}
