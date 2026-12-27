package de.raindancer118.damascium.mixin.sharing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.sharing.SharedChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Offers the blocks of each new chunk to the server in the same game, see {@link SharedChunks}. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@ModifyExpressionValue(
			method = "handleLevelChunkWithLight",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;replaceWithPacketData(IILnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;)Lnet/minecraft/world/level/chunk/LevelChunk;"))
	private LevelChunk damascium$shareWithServer(LevelChunk chunk) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null && chunk != null) {
			SharedChunks.shareBlocks(server, chunk);
		}
		return chunk;
	}
}
