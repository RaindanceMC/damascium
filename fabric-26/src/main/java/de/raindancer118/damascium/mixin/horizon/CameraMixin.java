package de.raindancer118.damascium.mixin.horizon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Far terrain has the same depth as everything else, so that has to reach as far. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	private float damascium$seeFarther(float far) {
		return Horizon.isInPlaceOfChunks() && !Horizon.isForPack() ? Math.max(far, FarPainter.farthest()) : far;
	}
}
