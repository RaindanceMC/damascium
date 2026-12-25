package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The last chunks need the textures, and Minecraft gives those away first. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "close", at = @At("HEAD"))
	private void damascium$finish(CallbackInfo ci) {
		Horizon.finish();
	}
}
