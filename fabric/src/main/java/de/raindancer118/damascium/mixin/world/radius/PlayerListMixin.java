package de.raindancer118.damascium.mixin.world.radius;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.PlayerReach;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Tells the players the view distance that the worlds really have. Minecraft sends the number from the settings, even if its worlds do not
 * go as far, and players of Damascium would see an edge there. Theorem 29 of docs/proof/world.md.
 */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
	@Shadow
	@Final
	private MinecraftServer server;

	@WrapOperation(
			method = "setViewDistance",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"))
	private void damascium$broadcastActualDistance(PlayerList self, Packet<?> packet, Operation<Void> broadcast,
			@Local(argsOnly = true) int viewDistance) {
		if (viewDistance <= PlayerReach.VANILLA_MAX_DISTANCE) {
			broadcast.call(self, packet);
			return;
		}
		for (var level : server.getAllLevels()) {
			level.getChunkSource().setViewDistance(viewDistance);
		}
		broadcast.call(self, new ClientboundSetChunkCacheRadiusPacket(damascium$actualDistance(viewDistance)));
	}

	@ModifyArg(
			method = "placeNewPlayer",
			index = 4,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;<init>(IZLjava/util/Set;IIIZZZLnet/minecraft/network/protocol/game/CommonPlayerSpawnInfo;Z)V"))
	private int damascium$actualDistance(int viewDistance) {
		for (var level : server.getAllLevels()) {
			viewDistance = Math.min(viewDistance, level.getChunkSource().chunkMap.serverViewDistance);
		}
		return viewDistance;
	}
}
