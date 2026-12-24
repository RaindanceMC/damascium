package de.raindancer118.damascium.mixin.world.ticking;

import de.raindancer118.damascium.world.LivingChunks;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes whether another mod has ever made chunks tick without a player. Then {@link LivingChunks} must not leave out those that are far
 * away.
 */
@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements LivingChunks.Forcing {
	@Unique
	private boolean damascium$hasForcedChunks;

	@Override
	public boolean damascium$hasForcedChunks() {
		return damascium$hasForcedChunks;
	}

	/** Only NeoForge has this method. */
	@Inject(
			method = "addRegionTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;Z)V",
			at = @At("HEAD"),
			require = 0,
			remap = false)
	private void damascium$noteForced(TicketType<?> type, ChunkPos chunk, int distance, Object key, boolean isForced, CallbackInfo ci) {
		damascium$hasForcedChunks |= isForced;
	}
}
