package de.raindancer118.damascium.mixin.world.arrival;

import de.raindancer118.damascium.world.UnpackedChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Unpacks chunks from the server on the network thread, see {@link UnpackedChunk}. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	/** Minecraft calls this method twice: first on the network thread, which only passes the packet on, and later on the render thread. */
	@Inject(method = "handleLevelChunkWithLight", at = @At("HEAD"))
	private void damascium$unpack(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		var current = level;
		if (current != null && !Minecraft.getInstance().isSameThread()) {
			UnpackedChunk.unpack(packet.getChunkData(), current, new ChunkPos(packet.getX(), packet.getZ()));
		}
	}

	@Inject(method = "updateLevelChunk", at = @At("HEAD"))
	private void damascium$begin(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
		UnpackedChunk.begin(data);
	}

	@Inject(method = "updateLevelChunk", at = @At("RETURN"))
	private void damascium$end(int x, int z, ClientboundLevelChunkPacketData data, CallbackInfo ci) {
		UnpackedChunk.end();
	}
}
