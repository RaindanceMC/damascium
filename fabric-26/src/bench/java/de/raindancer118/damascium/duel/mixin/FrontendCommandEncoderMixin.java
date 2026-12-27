package de.raindancer118.damascium.duel.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import de.raindancer118.damascium.duel.Split;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells {@link Split} the names of the passes. */
@Mixin(FrontendCommandEncoder.class)
abstract class FrontendCommandEncoderMixin {
	@Inject(
			method = "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;",
			at = @At("RETURN"))
	private void duel$begin(RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPass> result) {
		if (Split.IS_ON) {
			var name = descriptor.label() == null ? null : descriptor.label().get();
			Split.begin(result.getReturnValue(), name == null ? "pass" : name);
		}
	}
}
