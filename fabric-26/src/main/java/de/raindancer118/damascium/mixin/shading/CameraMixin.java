package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Packs know where depth ends, or everything far away has to be in it as well. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	private float damascium$far(float far) {
		float end = Shading.endOfDepth();
		return end > 0 ? end : far;
	}
}
