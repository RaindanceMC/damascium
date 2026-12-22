package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.duel.SkyProbe;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class SkyMixin {
	@WrapOperation(method = "renderSky", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"))
	private void duel$probe(VertexBuffer disc, Matrix4f view, Matrix4f projection, ShaderInstance shader, Operation<Void> draw) {
		if (SkyProbe.due()) {
			SkyProbe.report(shader, ((VertexBufferAccessor) disc).duel$array());
			System.out.println("  view " + view + " projection " + projection);
		}
		draw.call(disc, view, projection, shader);
	}
}
