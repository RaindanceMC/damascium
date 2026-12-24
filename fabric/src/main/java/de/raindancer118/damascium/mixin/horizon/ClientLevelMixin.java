package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The last chance to look through a chunk before it is gone. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "unload", at = @At("HEAD"))
	private void damascium$chunkLeft(LevelChunk chunk, CallbackInfo ci) {
		if (Horizon.current() != null && (Object) this == Minecraft.getInstance().level) {
			Horizon.current().chunkLeft(chunk);
		}
	}
}
