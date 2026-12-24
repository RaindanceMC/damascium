package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class PlayerProximityTest {
	/** Minecraft asks an entity, one that nobody has built and that only has a place. */
	@Test
	void measuresLikeMinecraft() throws ReflectiveOperationException {
		assertTrue(Chunks.HEIGHT.getHeight() > 0);
		var unsafe = Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		var entity = (Entity) ((Unsafe) unsafe.get(null)).allocateInstance(ArmorStand.class);
		var position = Entity.class.getDeclaredField("position");
		position.setAccessible(true);
		var distance = ChunkMap.class.getDeclaredMethod("euclideanDistanceSquared", ChunkPos.class, Entity.class);
		distance.setAccessible(true);
		var random = new Random(21);
		int close = 0, total = 300_000;
		for (int i = 0; i < total; i++) {
			int border = random.nextInt(3) * 29_000_000 - 29_000_000;
			var place = new Vec3(border + random.nextDouble() * 300, random.nextDouble() * 300, random.nextDouble() * 300 - border);
			// Half of them exactly at the edge
			if (random.nextBoolean()) {
				place = new Vec3(Math.floor(place.x / 8) * 8, 0, Math.floor(place.z / 8) * 8);
			}
			position.set(entity, place);
			var chunk = new ChunkPos((border >> 4) + random.nextInt(40) - 10, (-border >> 4) + random.nextInt(40) - 10);
			boolean minecrafts = (double) distance.invoke(null, chunk, entity) < 16384;
			assertEquals(minecrafts, PlayerProximity.isClose(chunk.x, chunk.z, place.x, place.z), chunk + " " + place);
			close += minecrafts ? 1 : 0;
		}
		assertTrue(close > total / 10 && close < total * 9 / 10, "" + close);
	}
}
