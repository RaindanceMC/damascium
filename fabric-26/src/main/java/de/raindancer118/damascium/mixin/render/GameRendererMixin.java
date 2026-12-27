package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarTerrain;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the {@link Engine} the projection that the picture is really drawn with, and {@link FarTerrain} when all of it is drawn. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** Only here it includes the steps of the player and what portals do to it. */
	@ModifyArg(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
	private Matrix4f damascium$project(Matrix4f projection) {
		if (Engine.current() != null) {
			Engine.current().project(projection);
		}
		return projection;
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$sendRest(CallbackInfo ci) {
		FarTerrain.sendRest();
	}
}
