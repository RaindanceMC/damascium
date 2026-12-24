package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which item it draws. */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$enter(ItemStack stack, ItemDisplayContext where, boolean left, PoseStack pose, MultiBufferSource buffers,
			int light, int overlay, BakedModel model, CallbackInfo ci) {
		Frame.item(stack);
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$leave(ItemStack stack, ItemDisplayContext where, boolean left, PoseStack pose, MultiBufferSource buffers,
			int light, int overlay, BakedModel model, CallbackInfo ci) {
		Frame.noItem();
	}
}
