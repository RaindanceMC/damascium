package de.raindancer118.damascium.mixin.sharing;

import de.raindancer118.damascium.sharing.SharedChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	@Inject(method = "updateLevelChunk", at = @At("RETURN"))
	private void damascium$haveItOnce(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		var chunk = server == null ? null : level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
		if (chunk != null) {
			SharedChunks.blocks(server, chunk);
		}
	}
}
