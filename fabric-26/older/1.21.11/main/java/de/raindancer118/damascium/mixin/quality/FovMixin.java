package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.PhotoCamera;
import de.raindancer118.damascium.helpers.Zoom;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** How far the picture is stretched while {@link Zoom} is on or a photo is taken. */
@Mixin(GameRenderer.class)
abstract class FovMixin {
	/** The hand has a field of view of its own and stays where it is. */
	@ModifyReturnValue(method = "getFov", at = @At("RETURN"))
	private float damascium$fov(float original, @Local(argsOnly = true) boolean isOfWorld) {
		if (!isOfWorld) {
			return original;
		}
		var photo = PhotoCamera.active();
		return photo == null ? (float) Zoom.narrower(original) : photo.degrees();
	}
}
