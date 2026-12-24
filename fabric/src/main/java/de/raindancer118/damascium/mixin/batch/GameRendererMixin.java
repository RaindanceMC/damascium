package de.raindancer118.damascium.mixin.batch;

import de.raindancer118.damascium.batch.PartShaders;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Throws the copies of {@link PartShaders} away before the shaders are loaded again. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "reloadShaders", at = @At("HEAD"))
	private void damascium$clearCopies(ResourceProvider resources, CallbackInfo ci) {
		PartShaders.clear();
	}
}
