package de.raindancer118.damascium.mixin.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram_neoforge;
import com.seibel.distanthorizons.core.render.RenderParam;
import de.raindancer118.damascium.lod.LodDraw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Draws the LODs with {@link LodDraw} instead, unless that does not know the shader. */
@Mixin(value = GlDhTerrainShaderProgram_neoforge.class, remap = false)
abstract class DhTerrainProgramMixin {
	/** Behind the event in which Iris sets up its program and framebuffer. DH skips its own loop when the list is null. */
	@ModifyVariable(
			method = "render",
			argsOnly = true,
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					shift = At.Shift.AFTER,
					target = "Lcom/seibel/distanthorizons/coreapi/DependencyInjection/ApiEventInjector;fireAllEvents(Ljava/lang/Class;Ljava/lang/Object;)Z"))
	private IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> damascium$draw(
			IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> containers,
			RenderParam param, EDhApiTerrainRenderPass pass) {
		return containers != null && LodDraw.draw(param, pass, containers) ? null : containers;
	}
}
