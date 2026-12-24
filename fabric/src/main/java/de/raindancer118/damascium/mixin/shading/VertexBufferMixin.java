package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Everything that Minecraft draws in the world comes through here. */
@Mixin(VertexBuffer.class)
abstract class VertexBufferMixin {
	@Unique
	private List<VertexMarks.Run> damascium$runs = List.of();

	@Inject(method = "upload", at = @At("HEAD"))
	private void damascium$keepRuns(MeshData mesh, CallbackInfo ci) {
		damascium$runs = VertexMarks.byIndex(((Marked) (Object) mesh).damascium$runs(), mesh);
	}

	@Inject(method = "_drawWithShader", at = @At("HEAD"), cancellable = true)
	private void damascium$draw(Matrix4f view, Matrix4f projection, ShaderInstance shader, CallbackInfo ci) {
		if (Frame.isDrawing() && Frame.draw((VertexBuffer) (Object) this, damascium$runs, view, projection, shader)) {
			ci.cancel();
		}
	}
}
