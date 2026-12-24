package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Clouds can hang at another height. */
@Mixin(DimensionSpecialEffects.class)
abstract class DimensionSpecialEffectsMixin {
	/** Not a number means that this world has no clouds. */
	@ModifyReturnValue(method = "getCloudHeight", at = @At("RETURN"))
	private float damascium$height(float ofWorld) {
		int height = Settings.get().cloudHeight;
		return height == Settings.CLOUDS_OF_WORLD || Float.isNaN(ofWorld) ? ofWorld : height;
	}
}
