package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.helpers.Zoom;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While zooming the mouse turns the view as far as it looks on the screen, and the wheel zooms. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void damascium$turn(LocalPlayer player, double x, double y, Operation<Void> original) {
		double zoom = Zoom.factor();
		original.call(player, x / zoom, y / zoom);
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void damascium$zoom(long window, double x, double y, CallbackInfo ci) {
		if (Zoom.scroll(y)) {
			ci.cancel();
		}
	}
}
