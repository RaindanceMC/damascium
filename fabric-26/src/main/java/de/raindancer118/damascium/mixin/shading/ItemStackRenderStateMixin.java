package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.ItemOwner;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which item it draws. */
@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements ItemOwner {
	/** Null if nothing was put in since it was empty. */
	@Unique
	private ItemStack damascium$item;

	@Override
	public void damascium$item(ItemStack item) {
		damascium$item = item;
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void damascium$forget(CallbackInfo ci) {
		damascium$item = null;
	}

	@Inject(method = "submit", at = @At("HEAD"))
	private void damascium$enter(CallbackInfo ci) {
		if (damascium$item != null) {
			Frame.item(damascium$item);
		}
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void damascium$leave(CallbackInfo ci) {
		if (damascium$item != null) {
			Frame.noItem();
		}
	}
}
