package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Reveal;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the camera where {@link Reveal} wants to take its picture from. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "setup", at = @At("RETURN"))
	private void duel$leaveThePlayer(CallbackInfo ci) {
		if (Reveal.place != null) {
			setRotation(Reveal.yaw, Reveal.pitch);
			setPosition(Reveal.place);
		}
	}
}
