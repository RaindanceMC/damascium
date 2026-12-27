package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ProcessExit;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the game from crashing at its end, see {@link ProcessExit}. After this Java stops as soon as its other threads are done. */
@Mixin(Minecraft.class)
abstract class ProcessExitMixin {
	@Inject(method = "exitWorldAndClose", at = @At("RETURN"))
	private void damascium$end(CallbackInfo ci) {
		ProcessExit.prepare();
	}
}
