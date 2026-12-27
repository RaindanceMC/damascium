package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

/** Waits for chunks: commands do nothing where none is, and what has not come yet makes everything look faster than it is. */
final class LoadedChunks {
	private static final int NEARBY = 4;
	/** Far away the server needs minutes for new land. */
	private static final int PAUSE_SECONDS = 10;
	/** So many looks in a row have to find the same number of chunks. */
	private static final int CALM_LOOKS = 4;

	private LoadedChunks() {}

	/** Holds back the next step until the server has everything around the place. */
	static void awaitNearby(Spot spot, int tries) {
		Steps.addFirst(() -> {
			if (isNearbyThere(spot)) {
				return;
			}
			if (tries == 0) {
				throw new IllegalStateException("No chunks at " + spot);
			}
			Steps.pause(1);
			awaitNearby(spot, tries - 1);
		});
	}

	private static boolean isNearbyThere(Spot spot) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		return server.submit(() -> {
			var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(Stage.world(spot.name()))));
			var middle = new ChunkPos(BlockPos.containing(spot.x(), 0, spot.z()));
			return ChunkPos.rangeClosed(middle, NEARBY).allMatch(chunk -> level.isPositionEntityTicking(chunk.getWorldPosition()));
		}).join();
	}

	/** Holds back the next step until no more chunks arrive. */
	static void awaitAll(int tries) {
		awaitAll(0, 1, tries);
	}

	private static void awaitAll(int before, int calmLooks, int tries) {
		int now = Minecraft.getInstance().level.getChunkSource().getLoadedChunksCount();
		System.out.println("DUEL chunks %,d".formatted(now));
		if (now == before && calmLooks == CALM_LOOKS || tries == 0) {
			return;
		}
		Steps.pause(PAUSE_SECONDS);
		Steps.addFirst(() -> awaitAll(now, now == before ? calmLooks + 1 : 1, tries - 1));
	}
}
