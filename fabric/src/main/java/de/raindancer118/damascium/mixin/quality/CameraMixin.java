package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The camera can follow a sneaking player at once instead of gliding down over a few ticks. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Entity entity;
	@Shadow
	private float eyeHeight;
	@Shadow
	private float eyeHeightOld;

	@Inject(method = "tick", at = @At("RETURN"))
	private void damascium$sneakAtOnce(CallbackInfo ci) {
		if (Settings.get().instantSneak && entity != null) {
			eyeHeight = entity.getEyeHeight();
			eyeHeightOld = eyeHeight;
		}
	}
}
