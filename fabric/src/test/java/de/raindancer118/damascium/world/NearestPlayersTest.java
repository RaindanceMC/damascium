package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class NearestPlayersTest {
	private static Unsafe unsafe;
	private static Field position;

	@BeforeAll
	static void open() throws ReflectiveOperationException {
		assertTrue(Chunks.HEIGHT.getHeight() > 0);
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		unsafe = (Unsafe) field.get(null);
		position = Entity.class.getDeclaredField("position");
		position.setAccessible(true);
	}

	private static void put(Entity entity, Random random) throws ReflectiveOperationException {
		// Whole numbers, so some are equally far away
		position.set(entity, new Vec3(random.nextInt(200), random.nextInt(9), random.nextInt(200)));
	}

	/** The loop of EntityGetter without a limit. */
	private static Entity minecrafts(List<Entity> all, Set<Entity> hidden, double x, double y, double z) {
		double least = -1.0;
		Entity best = null;
		for (var one : all) {
			if (!hidden.contains(one)) {
				double distance = one.distanceToSqr(x, y, z);
				if (least == -1.0 || distance < least) {
					least = distance;
					best = one;
				}
			}
		}
		return best;
	}

	@Test
	void findsWhomMinecraftFinds() throws ReflectiveOperationException {
		var random = new Random(24);
		for (int count = 0; count < 40; count++) {
			var all = new ArrayList<Entity>();
			// Not by their number, which these have none of
			var hidden = Collections.<Entity>newSetFromMap(new IdentityHashMap<>());
			for (int i = 0; i < count; i++) {
				var entity = (Entity) unsafe.allocateInstance(ArmorStand.class);
				all.add(entity);
				if (random.nextInt(4) == 0) {
					hidden.add(entity);
				}
			}
			var nearest = new NearestPlayers<>();
			for (int round = 0; round < 50; round++) {
				for (var entity : all) {
					put(entity, random);
				}
				nearest.invalidate();
				for (int i = 0; i < 12; i++) {
					double x = random.nextInt(200), y = random.nextInt(9), z = random.nextInt(200);
					assertSame(minecrafts(all, hidden, x, y, z), nearest.find(all, entity -> !hidden.contains(entity), x, y, z));
				}
			}
		}
	}
}
