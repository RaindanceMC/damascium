package de.raindancer118.damascium.duel.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import de.raindancer118.damascium.duel.Split;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Split} which part of the frame begins. */
@Mixin(FrontendRenderPass.class)
abstract class FrontendRenderPassMixin {
	@Inject(method = "close", at = @At("HEAD"))
	private void duel$end(CallbackInfo ci) {
		if (Split.IS_ON) {
			Split.end((RenderPass) this);
		}
	}

	@Inject(method = "pushDebugGroup", at = @At("RETURN"))
	private void duel$push(Supplier<String> name, CallbackInfo ci) {
		if (Split.IS_ON) {
			Split.begin((RenderPass) this, name.get());
		}
	}

	@Inject(method = "popDebugGroup", at = @At("HEAD"))
	private void duel$pop(CallbackInfo ci) {
		if (Split.IS_ON) {
			Split.end((RenderPass) this);
		}
	}
}
