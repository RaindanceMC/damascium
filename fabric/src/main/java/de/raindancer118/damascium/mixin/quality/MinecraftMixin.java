package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.engine.SmallWorld;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
	private void damascium$smallWorld(CallbackInfoReturnable<RenderTarget> result) {
		var target = SmallWorld.target();
		if (target != null) {
			result.setReturnValue(target);
		}
	}
}
