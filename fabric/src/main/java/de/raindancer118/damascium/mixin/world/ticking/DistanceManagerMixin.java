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

@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements LivingChunks.Forcing {
	@Unique
	private boolean damascium$forces;

	@Override
	public boolean damascium$forces() {
		return damascium$forces;
	}

	/** Only NeoForge has this, for chunks that shall tick even if nobody is there. */
	@Inject(
			method = "addRegionTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;Z)V",
			at = @At("HEAD"),
			require = 0,
			remap = false)
	private void damascium$force(TicketType<?> type, ChunkPos chunk, int distance, Object what, boolean isForced, CallbackInfo ci) {
		damascium$forces |= isForced;
	}
}
