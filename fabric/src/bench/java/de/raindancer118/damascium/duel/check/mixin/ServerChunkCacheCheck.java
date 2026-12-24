package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Compare;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** A chunk that somebody has just asked for is still the right one. */
@Mixin(value = ServerChunkCache.class, priority = 2000)
abstract class ServerChunkCacheCheck {
	@Shadow
	@Final
	Thread mainThread;

	@Shadow
	private ChunkHolder getVisibleChunkIfPresent(long name) {
		throw new AssertionError();
	}

	/** Around the whole method. An injection at its returns would not see those of the shortcut. */
	@WrapMethod(method = "getChunk")
	private ChunkAccess duel$recent(int x, int z, ChunkStatus status, boolean create, Operation<ChunkAccess> getChunk) {
		var chunk = getChunk.call(x, z, status, create);
		if (status == ChunkStatus.FULL && Thread.currentThread() == mainThread && chunk instanceof LevelChunk found) {
			var holder = getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
			Compare.chunk(holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL), found);
		}
		return chunk;
	}
}
