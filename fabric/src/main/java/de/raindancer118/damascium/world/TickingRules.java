package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;

/** Whether nobody else has a say in which chunks tick. See docs/proof/world.md, theorem 19. */
public final class TickingRules {
	private interface Asking<A, B> extends Function<A, B>, Serializable {}

	private interface Telling extends BiConsumer<ChunkHolder, LevelChunk>, Serializable {}

	public static final boolean IS_KNOWN = Stream.of("damascium$call", "damascium$nobodyIsMissing")
			.noneMatch(ours -> ForeignMixins.isChanged(ServerChunkCache.class, ours))
			&& Stream.of("damascium$comeOrGo", name(ChunkHolder::getTickingChunk), name(ChunkHolder::getTickingChunkFuture))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkHolder.class, method))
			&& Stream.of("damascium$number", name(ChunkMap::getChunks))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkMap.class, method));

	/** Whether nobody else has a say in what they tell about themselves. */
	public static final boolean ARE_NEWS_KNOWN = IS_KNOWN && !ForeignMixins.isChanged(ServerChunkCache.class, "damascium$onlyNews")
			&& Stream.of("damascium$tell", ForeignMixins.name((Telling) ChunkHolder::broadcastChanges))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkHolder.class, method));

	private TickingRules() {}

	private static <A, B> String name(Asking<A, B> question) {
		return ForeignMixins.name(question);
	}
}
