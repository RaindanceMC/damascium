package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.shading.GameDraw;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack what the vertices belong to that are drawn next. */
@Mixin(RenderType.class)
abstract class RenderTypeMixin {
	@Inject(method = "draw", at = @At("HEAD"))
	private void damascium$begin(MeshData mesh, CallbackInfo ci) {
		GameDraw.mesh(mesh);
	}

	@Inject(method = "draw", at = @At("RETURN"))
	private void damascium$end(MeshData mesh, CallbackInfo ci) {
		GameDraw.noMesh();
	}
}
