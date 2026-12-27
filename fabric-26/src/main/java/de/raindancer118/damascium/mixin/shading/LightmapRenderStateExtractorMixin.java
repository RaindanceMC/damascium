package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tells the shader pack how dark the effect in the deep dark makes the world. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	@ModifyReturnValue(method = "calculateDarknessScale", at = @At("RETURN"))
	private float damascium$tell(float strength) {
		if (Shading.isOn()) {
			Frame.darkness(strength * Minecraft.getInstance().options.darknessEffectScale().get().floatValue());
		}
		return strength;
	}
}
