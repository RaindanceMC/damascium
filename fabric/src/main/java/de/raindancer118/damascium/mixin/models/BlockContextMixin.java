package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells while the models of blocks are made. Shulker boxes and shulkers have the same model, but packs have two names for it. */
@Mixin(BlockEntityRendererProvider.Context.class)
abstract class BlockContextMixin {
	@Inject(method = "bakeLayer", at = @At("HEAD"))
	private void damascium$enter(CallbackInfoReturnable<ModelPart> cir) {
		PackModels.forBlock = true;
	}

	@Inject(method = "bakeLayer", at = @At("RETURN"))
	private void damascium$leave(CallbackInfoReturnable<ModelPart> cir) {
		PackModels.forBlock = false;
	}
}
