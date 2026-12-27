package de.raindancer118.damascium.mixin.world.arrival;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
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

	@WrapMethod(method = "updateLevelChunk")
	private void damascium$bringAlong(int x, int z, ClientboundLevelChunkPacketData data, Operation<Void> original) {
		UnpackedChunk.begin(data);
		try {
			original.call(x, z, data);
		} finally {
			UnpackedChunk.end();
		}
	}
}
