package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Host;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Host} how long each tick of the server takes. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Inject(method = "tickServer", at = @At("HEAD"))
	private void duel$begin(BooleanSupplier hasTime, CallbackInfo info) {
		Host.beginTick();
	}

	@Inject(method = "tickServer", at = @At("RETURN"))
	private void duel$end(BooleanSupplier hasTime, CallbackInfo info) {
		Host.endTick((MinecraftServer) (Object) this);
	}
}
