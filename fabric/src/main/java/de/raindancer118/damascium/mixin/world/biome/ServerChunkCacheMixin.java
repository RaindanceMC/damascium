package de.raindancer118.damascium.mixin.world.biome;

import de.raindancer118.damascium.world.Settled;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements Settled.Loaded {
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
		var holder = Thread.currentThread() == mainThread ? getVisibleChunkIfPresent(ChunkPos.asLong(x, z)) : null;
		return holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL);
	}
}
