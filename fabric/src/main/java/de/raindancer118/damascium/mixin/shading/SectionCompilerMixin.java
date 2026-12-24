package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Sections;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Marks the vertices of a section with the blocks they come from as soon as Minecraft has built it, see {@link Sections}. */
@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
	/** NeoForge has a second one, and the first only calls it. The same marks twice do no harm. */
	@ModifyReturnValue(method = "compile*", at = @At("RETURN"))
	private SectionCompiler.Results damascium$mark(SectionCompiler.Results results, @Local(argsOnly = true) SectionPos at,
			@Local(argsOnly = true) RenderChunkRegion region) {
		Sections.mark(results, at, region);
		return results;
	}
}
