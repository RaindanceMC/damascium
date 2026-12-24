package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class NearbyEntitiesTest {
	private record Dot(int id) implements EntityAccess {
		@Override
		public int getId() {
			return id;
		}

		@Override
		public UUID getUUID() {
			return new UUID(0, id);
		}

		@Override
		public BlockPos blockPosition() {
			return BlockPos.ZERO;
		}

		@Override
		public AABB getBoundingBox() {
			return new AABB(BlockPos.ZERO);
		}

		@Override
		public void setLevelCallback(EntityInLevelCallback callback) {}

		@Override
		public Stream<? extends EntityAccess> getSelfAndPassengers() {
			return Stream.of(this);
		}

		@Override
		public Stream<? extends EntityAccess> getPassengersAndSelf() {
			return Stream.of(this);
		}

		@Override
		public void setRemoved(Entity.RemovalReason reason) {}

		@Override
		public boolean shouldBeSaved() {
			return true;
		}

		@Override
		public boolean isAlwaysTicking() {
			return false;
		}
	}

	private static AbortableIterationConsumer<EntitySection<EntityAccess>> collect(List<EntitySection<EntityAccess>> found, int most) {
		return section -> {
			found.add(section);
			return found.size() >= most ? AbortableIterationConsumer.Continuation.ABORT : AbortableIterationConsumer.Continuation.CONTINUE;
		};
	}

	@Test
	void visitsTheSameSectionsInTheSameOrder() {
		var random = new Random(3);
		int visited = 0;
		for (int round = 0; round < 200; round++) {
			var storage = new EntitySectionStorage<>(EntityAccess.class,
					chunk -> (chunk & 3) == 0 ? Visibility.HIDDEN : Visibility.TICKING);
			for (int i = 0; i < 400; i++) {
				var section = storage
						.getOrCreateSection(SectionPos.asLong(random.nextInt(8) - 4, random.nextInt(8) - 4, random.nextInt(8) - 4));
				if (random.nextInt(4) > 0) {
					section.add(new Dot(i));
				}
			}
			for (int i = 0; i < 200; i++) {
				double x = random.nextDouble() * 140 - 70, y = random.nextDouble() * 140 - 70, z = random.nextDouble() * 140 - 70;
				var box = new AABB(x, y, z, x + random.nextDouble() * 50, y + random.nextDouble() * 50, z + random.nextDouble() * 50);
				int most = random.nextBoolean() ? 3 : Integer.MAX_VALUE;
				var expected = new ArrayList<EntitySection<EntityAccess>>();
				storage.forEachAccessibleNonEmptySection(box, collect(expected, most));
				var found = new ArrayList<EntitySection<EntityAccess>>();
				if (NearbyEntities.visit(storage.sections, box, collect(found, most))) {
					assertEquals(expected, found);
					visited += found.size();
				} else {
					assertTrue(found.isEmpty());
				}
			}
		}
		assertTrue(visited > 100_000, "only " + visited);
	}

	@Test
	void knowsWhoIsSolid() throws ReflectiveOperationException {
		var solid = List.of(Boat.class, Shulker.class, EnderDragon.class);
		for (var type : List.of(Boat.class, Shulker.class, EnderDragon.class, Cow.class)) {
			assertEquals(solid.contains(type), SolidEntities.isSolid(empty(type)), type.getName());
		}
		assertTrue(SolidEntities.hasOwnRule(empty(Boat.class)));
		assertFalse(SolidEntities.hasOwnRule(empty(Cow.class)));
	}

	/** Only the class counts, and entities cannot be made without a world. */
	private static <T> T empty(Class<T> type) throws ReflectiveOperationException {
		Chunks.HEIGHT.getHeight();
		var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
	}
}
