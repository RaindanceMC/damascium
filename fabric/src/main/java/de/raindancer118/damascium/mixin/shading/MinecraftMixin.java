package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.PackPage;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Offers shader packs in the settings, and turns the five pictures of fabulous graphics off while one draws. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$offerPacks(CallbackInfo ci) {
		PackPage.open();
	}

	/** Fabulous graphics sort by drawing into five pictures, a pack does that on its own. */
	@Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
	private static void damascium$onePicture(CallbackInfoReturnable<Boolean> result) {
		if (Shading.isOn()) {
			result.setReturnValue(false);
		}
	}
}
