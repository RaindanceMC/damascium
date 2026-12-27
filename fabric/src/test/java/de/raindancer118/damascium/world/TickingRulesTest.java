package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Where entities may move, asked by block with what we remember and by chunk without. */
class TickingRulesTest {
	private static final class Nothing implements EntityPersistentStorage<EntityAccess> {
		@Override
		public CompletableFuture<ChunkEntities<EntityAccess>> loadEntities(ChunkPos pos) {
			return new CompletableFuture<>();
		}

		@Override
		public void storeEntities(ChunkEntities<EntityAccess> entities) {}

		@Override
		public void flush(boolean wait) {}
	}

	/** Up to 1.21.11 a {@link ChunkPos} wants to know all kinds of chunks. */
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static int far(Random random) {
		return switch (random.nextInt(4)) {
			case 0 -> -1;
			case 1 -> 0;
			case 2 -> 29_999_984 >> 4;
			default -> -30_000_000 >> 4;
		};
	}

	@Test
	void blocksAnswerLikeTheirChunk() {
		var random = new Random(6);
		var manager = new PersistentEntitySectionManager<>(EntityAccess.class, null, new Nothing());
		int moving = 0, total = 200_000;
		int x = 0, z = 0;
		for (int i = 0; i < total; i++) {
			if (random.nextInt(3) == 0) {
				x = far(random);
				z = far(random);
			}
			if (random.nextInt(4) == 0) {
				// Often the chunk that was asked for last, whose answer must not stay
				var changed = random.nextBoolean() ? new ChunkPos(x, z) : new ChunkPos(far(random), far(random));
				manager.updateChunkStatus(changed, Visibility.values()[random.nextInt(3)]);
			}
			var pos = new BlockPos((x << 4) + random.nextInt(16), random.nextInt(600) - 200, (z << 4) + random.nextInt(16));
			boolean moves = manager.canPositionTick(new ChunkPos(x, z));
			assertEquals(moves, manager.canPositionTick(pos), pos + " " + i);
			moving += moves ? 1 : 0;
		}
		assertTrue(moving > total / 10 && moving < total * 9 / 10, "" + moving);
	}
}
