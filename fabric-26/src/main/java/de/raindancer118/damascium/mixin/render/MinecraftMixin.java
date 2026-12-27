package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void damascium$beginFrame(boolean advance, CallbackInfo ci) {
		Engine.beginFrame();
	}
}
