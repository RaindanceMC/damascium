package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class CollisionSweepTest {
	@Test
	void stopsWhereverMinecraftFindsACollision() {
		var random = new Random(2);
		int collisions = 0, stops = 0, places = 0;
		for (int round = 0; round < 40; round++) {
			var place = Place.random(random);
			for (int i = 0; i < 500; i++) {
				double x = random.nextDouble() * 44 - 14, y = random.nextDouble() * 110 - 40, z = random.nextDouble() * 44 - 14;
				boolean flat = random.nextInt(3) == 0;
				var box = new AABB(x, y, z, x + random.nextDouble() * 3, y + (flat ? 1e-6 : random.nextDouble() * 20),
						z + random.nextDouble() * 3);
				if (random.nextInt(4) == 0) {
					box = new AABB(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.ceil(box.maxX), Mth.ceil(box.maxY),
							Mth.ceil(box.maxZ));
				}
				var expected = new ArrayList<BlockPos>();
				new BlockCollisions<>(place, (Entity) null, box, random.nextInt(8) == 0, (pos, shape) -> pos.immutable())
						.forEachRemaining(expected::add);
				var cursor = new Cursor3D(Mth.floor(box.minX - 1e-7) - 1, Mth.floor(box.minY - 1e-7) - 1, Mth.floor(box.minZ - 1e-7) - 1,
						Mth.floor(box.maxX + 1e-7) + 1, Mth.floor(box.maxY + 1e-7) + 1, Mth.floor(box.maxZ + 1e-7) + 1);
				var sweep = new CollisionSweep(place, cursor, box);
				int next = 0;
				long last = -1;
				while (sweep.advance()) {
					long at = cursor.x + (long) cursor.width * (cursor.y + (long) cursor.height * cursor.z);
					assertTrue(at > last, "goes back");
					last = at;
					if (next < expected.size() && expected.get(next).equals(new BlockPos(cursor.nextX(), cursor.nextY(), cursor.nextZ()))) {
						next++;
					}
					stops++;
				}
				assertTrue(!sweep.advance(), "goes on after the end");
				assertEquals(expected.size(), next,
						"missed " + (next < expected.size() ? expected.get(next) : "nothing") + " around " + box);
				collisions += expected.size();
				places += cursor.width * cursor.height * cursor.depth;
			}
		}
		assertTrue(collisions > 20_000, "only " + collisions + " collisions");
		assertTrue(stops < places / 2, stops + " stops at " + places + " places");
	}

	/** A fence reaches into the block above it and nowhere else. */
	@Test
	void asksFencesOnlyFromAbove() {
		assertTrue(!Chunks.ALL.isEmpty(), "Minecraft has to be started first");
		for (var block : List.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.OAK_FENCE_GATE)) {
			var place = Place.full(block.defaultBlockState());
			var cursor = new Cursor3D(2, 2, 2, 6, 6, 6);
			var sweep = new CollisionSweep(place, cursor, new AABB(3.1, 3.1, 3.1, 5.9, 5.9, 5.9));
			int stops = 0;
			while (sweep.advance()) {
				assertTrue(cursor.x > 0 && cursor.x < 4 && cursor.z > 0 && cursor.z < 4 && cursor.y < 4, block + " asked from the side");
				stops++;
			}
			assertEquals(3 * 3 * 3 + 3 * 3, stops, block.toString());
		}
	}
}
