package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ProcessExit;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the game from hanging at its end, see {@link ProcessExit}. From 26.2 on Minecraft does not stop Java itself. */
@Mixin(Minecraft.class)
abstract class ProcessExitMixin {
	@Inject(method = "destroy", at = @At(value = "INVOKE", target = "Ljava/lang/System;exit(I)V", remap = false))
	private void damascium$end(CallbackInfo ci) {
		ProcessExit.prepare();
	}
}
