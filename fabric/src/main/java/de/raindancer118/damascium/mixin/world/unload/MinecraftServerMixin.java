package de.raindancer118.damascium.mixin.world.unload;

import de.raindancer118.damascium.world.IdleSaving;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs {@link IdleSaving} as soon as a tick is over. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private long nextTickTimeNanos;

	@Shadow
	public abstract Iterable<ServerLevel> getAllLevels();

	/** Compares with the time itself, because {@code MinecraftServer.haveTime} would give a late tick another 50 ms here. */
	@Inject(method = "waitUntilNextTick", at = @At("HEAD"))
	private void damascium$saveChanged(CallbackInfo ci) {
		for (var level : getAllLevels()) {
			((IdleSaving.Saving) level.getChunkSource().chunkMap).damascium$saveChanged(() -> Util.getNanos() < nextTickTimeNanos);
		}
	}
}
