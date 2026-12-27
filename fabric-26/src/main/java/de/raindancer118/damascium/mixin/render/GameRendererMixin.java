package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Tells the {@link Engine} the projection that the picture is really drawn with. */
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
}
