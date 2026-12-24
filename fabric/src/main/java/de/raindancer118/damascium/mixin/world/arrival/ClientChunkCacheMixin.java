package de.raindancer118.damascium.mixin.world.arrival;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.UnpackedChunk;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
	@WrapOperation(
			method = "replaceWithPacketData",
			at = @At(
					value = "NEW",
					target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/chunk/LevelChunk;"))
	private LevelChunk damascium$takeUnpacked(Level level, ChunkPos pos, Operation<LevelChunk> original) {
		var chunk = UnpackedChunk.take(level, pos);
		return chunk != null ? chunk : original.call(level, pos);
	}
}
