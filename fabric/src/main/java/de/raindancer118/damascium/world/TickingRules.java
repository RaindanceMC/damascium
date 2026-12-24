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

/** Whether {@link TickingChunks} can take the place of Minecraft's own search, or whether another mod changes what it relies on. */
public final class TickingRules {
	/** Only there to get the name of a method, which differs between the loaders. */
	private interface MethodReference<A, B> extends Function<A, B>, Serializable {}

	/** Like {@link MethodReference}. */
	private interface BroadcastChanges extends BiConsumer<ChunkHolder, LevelChunk>, Serializable {}

	/** No other mod decides which chunks tick. */
	public static final boolean IS_LIST_RELIABLE = Stream.of("damascium$call", "damascium$nobodyIsMissing")
			.noneMatch(handler -> ForeignMixins.isChanged(ServerChunkCache.class, handler))
			&& Stream.of("damascium$comeOrGo", name(ChunkHolder::getTickingChunk), name(ChunkHolder::getTickingChunkFuture))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkHolder.class, method))
			&& Stream.of("damascium$number", name(ChunkMap::getChunks))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkMap.class, method));

	/** Also, no other mod decides which changes the players hear of. */
	public static final boolean ARE_CHANGES_RELIABLE = IS_LIST_RELIABLE
			&& !ForeignMixins.isChanged(ServerChunkCache.class, "damascium$onlyNews")
			&& Stream.of("damascium$tell", ForeignMixins.name((BroadcastChanges) ChunkHolder::broadcastChanges))
					.noneMatch(method -> ForeignMixins.isChanged(ChunkHolder.class, method));

	private TickingRules() {}

	private static <A, B> String name(MethodReference<A, B> method) {
		return ForeignMixins.name(method);
	}
}
