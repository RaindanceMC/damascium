package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.Continuation;
import net.minecraft.world.entity.Entity;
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
		public boolean isRemoved() {
			return false;
		}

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
			return found.size() >= most ? Continuation.ABORT : Continuation.CONTINUE;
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
}
