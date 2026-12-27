package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Which chunks come and go. When one leaves, that is the last chance to look through it. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** Others may show another world. */
	@Unique
	private Horizon damascium$horizon() {
		return (Object) this == Minecraft.getInstance().level ? Horizon.current() : null;
	}

	@Inject(method = "onChunkLoaded", at = @At("HEAD"))
	private void damascium$chunkLoaded(ChunkPos pos, CallbackInfo ci) {
		var horizon = damascium$horizon();
		if (horizon != null) {
			horizon.chunkLoaded(pos.x(), pos.z());
		}
	}

	@Inject(method = "unload", at = @At("HEAD"))
	private void damascium$chunkLeft(LevelChunk chunk, CallbackInfo ci) {
		var horizon = damascium$horizon();
		if (horizon != null) {
			horizon.chunkLeft(chunk);
		}
	}
}
