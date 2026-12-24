package de.raindancer118.damascium.bench.mixin;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram_neoforge;
import com.seibel.distanthorizons.core.render.RenderParam;
import de.raindancer118.damascium.bench.Bench;
import de.raindancer118.damascium.bench.GpuTimer;
import org.lwjgl.opengl.GL30C;
import de.raindancer118.damascium.bench.PassStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times both passes over the LODs, and can leave out their pixels to see what those cost. */
@Mixin(value = GlDhTerrainShaderProgram_neoforge.class, remap = false)
abstract class DhPassMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void bench$begin(RenderParam param, EDhApiTerrainRenderPass pass, IDhApiReadOnlyList<?> containers, CallbackInfo ci) {
		if (pass == EDhApiTerrainRenderPass.OPAQUE && containers != null) {
			long vertices = 0;
			for (int i = 0; i < containers.size(); i++) {
				var section = (IDhApiTerrainBufferContainer) containers.get(i);
				for (var buffers : new IDhApiVertexBufferWrapper[][] {section.getVboOpaqueWrappers(),
					section.getVboTransparentWrappers()}) {
					for (var buffer : buffers) {
						vertices += buffer == null ? 0 : buffer.getVertexCount();
					}
				}
			}
			Bench.lodVertices = vertices;
		}
		GpuTimer.beginPass("DH " + pass);
		PassStats.begin("DH " + pass);
		if (Bench.experiment.equals("discard")) {
			GL30C.glEnable(GL30C.GL_RASTERIZER_DISCARD);
		} else if (Bench.experiment.equals("scissor")) {
			GL30C.glEnable(GL30C.GL_SCISSOR_TEST);
			GL30C.glScissor(0, 0, 1, 1);
		}
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void bench$end(RenderParam param, EDhApiTerrainRenderPass pass, IDhApiReadOnlyList<?> containers, CallbackInfo ci) {
		GL30C.glDisable(GL30C.GL_RASTERIZER_DISCARD);
		GL30C.glDisable(GL30C.GL_SCISSOR_TEST);
		PassStats.end("DH " + pass);
		GpuTimer.endPass();
	}
}
