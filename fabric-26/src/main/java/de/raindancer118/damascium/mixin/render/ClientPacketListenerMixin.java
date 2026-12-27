package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the {@link Engine} when a chunk is ready to be built. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	/** The chunk came earlier, but nothing gets built without its light. */
	@Inject(method = "enableChunkLight", at = @At("TAIL"))
	private void damascium$loaded(LevelChunk chunk, int x, int z, CallbackInfo ci) {
		if (Engine.current() != null) {
			Engine.current().chunkLoaded(x, z);
		}
	}
}
