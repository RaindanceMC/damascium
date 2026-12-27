package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.engine.ScaledWorld;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While the world is drawn with fewer pixels, everybody who asks for the main render target gets the smaller one. */
@Mixin(GameRenderer.class)
abstract class SmallWorldMixin {
	@ModifyReturnValue(method = "mainRenderTarget", at = @At("RETURN"))
	private RenderTarget damascium$smallWorld(RenderTarget window) {
		var target = ScaledWorld.target();
		return target == null ? window : target;
	}
}
