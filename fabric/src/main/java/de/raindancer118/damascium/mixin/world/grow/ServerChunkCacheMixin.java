package de.raindancer118.damascium.mixin.world.grow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.ChunkPrefetch;
import de.raindancer118.damascium.world.PlayerProximity;
import de.raindancer118.damascium.world.RecentChunks;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Brings the chunks of a tick into the processor's cache before their turn, see {@link ChunkPrefetch}, and asks for the distance to the
 * players first, see {@link PlayerProximity}.
 */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
	private Iterator<ServerChunkCache.ChunkAndHolder> damascium$readAhead(List<ServerChunkCache.ChunkAndHolder> chunks,
			Operation<Iterator<ServerChunkCache.ChunkAndHolder>> iterate) {
		var proximity = ((PlayerProximity.Players) chunkMap).damascium$proximity();
		var recent = (Object) this instanceof RecentChunks.Keeper keeper ? keeper : null;
		int version = recent == null ? 0 : recent.damascium$version();
		return new ChunkPrefetch<>(chunks, iterate.call(chunks), ServerChunkCache.ChunkAndHolder::chunk,
				chunk -> proximity.isPlayerNear(chunk.getPos()), chunk -> {
					// If levels have changed since the tick began, the chunk may not tick any more
					if (recent != null && recent.damascium$version() == version) {
						recent.damascium$putRecent((LevelChunk) chunk);
					}
				});
	}

	@WrapOperation(
			method = "tickChunks",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerLevel;isNaturalSpawningAllowed(Lnet/minecraft/world/level/ChunkPos;)Z"))
	private boolean damascium$firstTheDistance(ServerLevel level, ChunkPos chunk, Operation<Boolean> isAllowed) {
		return ((PlayerProximity.Players) chunkMap).damascium$proximity().isPlayerNear(chunk) && isAllowed.call(level, chunk);
	}
}
