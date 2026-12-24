package de.raindancer118.damascium.mixin.world.biome;

import de.raindancer118.damascium.world.RecentChunks;
import de.raindancer118.damascium.world.SingleBiome;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Finds finished chunks for {@link SingleBiome} without loading them or waiting for them. */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements SingleBiome.Loaded {
	@Shadow
	@Final
	Thread mainThread;

	@Shadow
	private ChunkHolder getVisibleChunkIfPresent(long key) {
		throw new AssertionError();
	}

	/** Like {@code getChunkNow}, but does not put the chunk into Minecraft's cache, where others expect chunks with a ticket. */
	@Override
	public ChunkAccess damascium$getLoaded(int x, int z) {
		if (Thread.currentThread() != mainThread) {
			return null;
		}
		long key = ChunkPos.asLong(x, z);
		if ((Object) this instanceof RecentChunks.Keeper keeper) {
			var chunk = keeper.damascium$getTicking(key);
			if (chunk != null) {
				return chunk;
			}
		}
		var holder = getVisibleChunkIfPresent(key);
		return holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL);
	}
}
