package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.renderer.debug.OctreeDebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The debug screen can show the tree Minecraft keeps its sections in. While the engine has them there is none, and the game would crash.
 */
@Mixin(OctreeDebugRenderer.class)
abstract class OctreeDebugRendererMixin {
	@Inject(method = "emitGizmos", at = @At("HEAD"), cancellable = true)
	private void damascium$hasTree(CallbackInfo ci) {
		if (Engine.current() != null) {
			ci.cancel();
		}
	}
}
