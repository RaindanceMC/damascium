package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class AroundTest {
	@Test
	void findsWhatAStreamFinds() {
		var random = new Random(10);
		int found = 0;
		for (int round = 0; round < 30; round++) {
			var place = Place.random(random);
			for (int i = 0; i < 1000; i++) {
				double x = random.nextDouble() * 28 - 14, y = random.nextDouble() * 120 - 50, z = random.nextDouble() * 28 - 14;
				var box = new AABB(x, y, z, x + random.nextDouble() * 2, y + random.nextDouble() * 3, z + random.nextDouble() * 2);
				var wanted = random.nextBoolean() ? Blocks.STONE : place.getBlockState(BlockPos.containing(box.maxX, box.maxY, box.maxZ)).getBlock();
				boolean none = Around.none(place, box, state -> state.is(wanted));
				assertEquals(place.getBlockStates(box).noneMatch(state -> state.is(wanted)), none);
				found += none ? 0 : 1;
			}
		}
		assertTrue(found > 5000 && found < 25_000, "found " + found);
	}
}
