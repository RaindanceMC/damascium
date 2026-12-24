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

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements SingleBiome.Loaded {
	@Shadow
	@Final
	Thread mainThread;

	@Shadow
	private ChunkHolder getVisibleChunkIfPresent(long name) {
		throw new AssertionError();
	}

	/** Like getChunkNow, which also remembers the chunk for those who would give it a ticket otherwise. */
	@Override
	public ChunkAccess damascium$loaded(int x, int z) {
		if (Thread.currentThread() != mainThread) {
			return null;
		}
		long name = ChunkPos.asLong(x, z);
		if ((Object) this instanceof RecentChunks.Keeper keeper) {
			var chunk = keeper.damascium$atHand(name);
			if (chunk != null) {
				return chunk;
			}
		}
		var holder = getVisibleChunkIfPresent(name);
		return holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL);
	}
}
