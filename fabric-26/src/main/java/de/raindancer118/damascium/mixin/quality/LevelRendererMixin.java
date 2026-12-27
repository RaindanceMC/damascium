package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rain, splashes and the sky with its sun, moon and stars can be switched off one by one. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@ModifyReturnValue(method = "shouldRenderSky", at = @At("RETURN"))
	private boolean damascium$sky(boolean isThere) {
		return isThere && Settings.get().sky;
	}
}
