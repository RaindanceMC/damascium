package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Shading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Flywheel's own shaders know nothing of a pack. Once it hears of one, it leaves its things to Minecraft's renderers. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.FlwLibLinkImpl", remap = false)
abstract class FlywheelMixin {
	@Inject(method = "isShaderPackInUse", at = @At("HEAD"), cancellable = true)
	private void damascium$tellOfPack(CallbackInfoReturnable<Boolean> cir) {
		if (Shading.isOn()) {
			cir.setReturnValue(true);
		}
	}
}
