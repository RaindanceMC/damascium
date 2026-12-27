package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.ItemOwner;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes which item a model was made for. */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
	@Inject(method = "appendItemLayers", at = @At("HEAD"))
	private void damascium$note(CallbackInfo ci, @Local(argsOnly = true) ItemStackRenderState into,
			@Local(argsOnly = true) ItemStack item) {
		if (Shading.isOn()) {
			((ItemOwner) into).damascium$item(item);
		}
	}
}
