package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

class CollidersTest {
	private static final Direction.Axis[] AXES = Direction.Axis.values();

	private static final class Thing extends Entity {
		Thing() {
			super(EntityType.MARKER, null);
		}

		@Override
		protected void defineSynchedData(SynchedEntityData.Builder builder) {
		}

		@Override
		protected void readAdditionalSaveData(CompoundTag tag) {
		}

		@Override
		protected void addAdditionalSaveData(CompoundTag tag) {
		}
	}

	@Test
	void stopsEverythingWhereMinecraftDoes() {
		var random = new Random(8);
		int blocks = 0, stopped = 0, carried = 0;
		for (int round = 0; round < 40; round++) {
			var place = Place.random(random);
			var thing = new Thing();
			for (int i = 0; i < 400; i++) {
				double x = random.nextDouble() * 40 - 12, y = random.nextDouble() * 110 - 40, z = random.nextDouble() * 40 - 12;
				if (random.nextInt(3) == 0) {
					y = Math.rint(y);
				}
				if (random.nextInt(5) == 0) {
					x = Math.rint(x * 16) / 16;
				}
				thing.setPos(x, y, z);
				var body = new AABB(x - 0.45, y, z - 0.45, x + 0.45, y + 1.4, z + 0.45);
				var box = body.inflate(random.nextDouble(), random.nextDouble(), random.nextDouble());
				var expected = new ArrayList<VoxelShape>();
				new BlockCollisions<>(place, thing, box, false, (pos, shape) -> shape).forEachRemaining(expected::add);
				var found = Colliders.around(place, thing, box, List.of());
				assertEquals(expected.size(), found.size());
				for (int s = 0; s < found.size(); s++) {
					assertEquals(expected.get(s).toAabbs(), found.get(s).toAabbs());
				}
				blocks += found.size();
				for (int way = 0; way < 12; way++) {
					var axis = AXES[random.nextInt(3)];
					double wanted = (random.nextDouble() - 0.5) * Math.pow(10, 1 - random.nextInt(9));
					double nudge = random.nextInt(3) * 1e-7 * (random.nextInt(3) - 1);
					var from = body.move(nudge, nudge, nudge);
					double got = Shapes.collide(axis, from, found, wanted);
					assertEquals(Shapes.collide(axis, from, expected, wanted), got);
					if (got != wanted) {
						stopped++;
					}
				}
				var feet = new AABB(body.minX, y - 1e-6, body.minZ, body.maxX, y, body.maxZ);
				var carrier = Colliders.supporting(place, thing, feet);
				assertEquals(place.findSupportingBlock(thing, feet), carrier);
				if (carrier.isPresent()) {
					carried++;
				}
			}
		}
		assertTrue(blocks > 30_000 && stopped > 10_000 && carried > 1000, blocks + " blocks, " + stopped + " stops, " + carried + " carried");
	}
}
