package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.PlayerProximity;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Asks {@link PlayerProximity} before Minecraft looks for the players near a chunk. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements PlayerProximity.Players {
	@Shadow
	@Final
	private PlayerMap playerMap;

	@Override
	public PlayerProximity damascium$proximity() {
		return ((PlayerProximity.Players) (Object) playerMap).damascium$proximity();
	}

	@Inject(method = "anyPlayerCloseEnoughForSpawning", at = @At("HEAD"), cancellable = true)
	private void damascium$firstTheDistance(ChunkPos chunk, CallbackInfoReturnable<Boolean> cir) {
		if (!damascium$proximity().isPlayerNear(chunk)) {
			cir.setReturnValue(false);
		}
	}
}
