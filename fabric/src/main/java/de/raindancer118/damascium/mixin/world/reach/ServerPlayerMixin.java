package de.raindancer118.damascium.mixin.world.reach;

import de.raindancer118.damascium.world.PlayerReach;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link PlayerReach} when a player asks for another view distance. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Shadow
	public abstract ServerLevel serverLevel();

	@Inject(method = "updateOptions", at = @At("TAIL"))
	private void damascium$noteViewDistance(CallbackInfo ci) {
		((PlayerReach.Keeper) serverLevel().getChunkSource().chunkMap.getDistanceManager())
				.damascium$viewDistanceChanged((ServerPlayer) (Object) this);
	}
}
