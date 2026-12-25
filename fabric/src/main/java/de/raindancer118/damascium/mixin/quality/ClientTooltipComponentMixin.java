package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.helpers.TooltipPictures;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft gives up on pictures it does not know. */
@Mixin(ClientTooltipComponent.class)
interface ClientTooltipComponentMixin {
	@Inject(
			method = "create(Lnet/minecraft/world/inventory/tooltip/TooltipComponent;)"
					+ "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;",
			at = @At("HEAD"),
			cancellable = true)
	private static void damascium$draw(TooltipComponent what, CallbackInfoReturnable<ClientTooltipComponent> cir) {
		var ours = TooltipPictures.draw(what);
		if (ours != null) {
			cir.setReturnValue(ours);
		}
	}
}
