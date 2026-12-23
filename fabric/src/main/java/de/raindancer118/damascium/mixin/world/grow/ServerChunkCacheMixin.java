package de.raindancer118.damascium.mixin.world.grow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.Ahead;
import de.raindancer118.damascium.world.Close;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
	private Iterator<ServerChunkCache.ChunkAndHolder> damascium$readAhead(List<ServerChunkCache.ChunkAndHolder> chunks, Operation<Iterator<ServerChunkCache.ChunkAndHolder>> iterate) {
		var close = ((Close.Players) chunkMap).damascium$close();
		return new Ahead<>(chunks, iterate.call(chunks), ServerChunkCache.ChunkAndHolder::chunk, chunk -> close.isAnybody(chunk.getPos()));
	}

	/** Most chunks are far away from everybody, and that takes no map to find out. */
	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isNaturalSpawningAllowed(Lnet/minecraft/world/level/ChunkPos;)Z"))
	private boolean damascium$firstTheDistance(ServerLevel level, ChunkPos chunk, Operation<Boolean> isAllowed) {
		return ((Close.Players) chunkMap).damascium$close().isAnybody(chunk) && isAllowed.call(level, chunk);
	}
}
