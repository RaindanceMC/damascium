package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.shading.LastFog;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps for the shader pack where the fog is. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyExpressionValue(method = "setupFog", at = @At(value = "NEW", target = "net/minecraft/client/renderer/fog/FogData"))
	private FogData damascium$keep(FogData fog) {
		return LastFog.known = fog;
	}
}
