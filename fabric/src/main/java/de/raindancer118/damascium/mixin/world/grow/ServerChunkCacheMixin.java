package de.raindancer118.damascium.mixin.world.grow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.Ahead;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	private DistanceManager distanceManager;

	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
	private Iterator<ServerChunkCache.ChunkAndHolder> damascium$readAhead(List<ServerChunkCache.ChunkAndHolder> chunks, Operation<Iterator<ServerChunkCache.ChunkAndHolder>> iterate) {
		return new Ahead<>(chunks, iterate.call(chunks), ServerChunkCache.ChunkAndHolder::chunk, chunk -> distanceManager.hasPlayersNearby(chunk.getPos().toLong()));
	}
}
