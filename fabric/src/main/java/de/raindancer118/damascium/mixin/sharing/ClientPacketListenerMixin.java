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

/** Offers the blocks of each new chunk to the server in the same game, see {@link SharedChunks}. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	@Inject(method = "updateLevelChunk", at = @At("RETURN"))
	private void damascium$shareWithServer(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		var chunk = server == null ? null : level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
		if (chunk != null) {
			SharedChunks.shareBlocks(server, chunk);
		}
	}
}
