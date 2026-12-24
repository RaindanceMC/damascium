package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.HorizonServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whatever changes a chunk, it goes to the disk afterwards. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Shadow
	@Final
	ServerLevel level;

	@Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("RETURN"))
	private void damascium$chunkSaved(ChunkAccess chunk, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValueZ() && chunk instanceof LevelChunk whole) {
			HorizonServer.chunkSaved(level, whole);
		}
	}
}
