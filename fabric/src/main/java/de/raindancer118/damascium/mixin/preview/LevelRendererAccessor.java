package de.raindancer118.damascium.mixin.preview;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The render targets of the preview, which Minecraft only frees for the renderer of the world. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
	@Invoker("deinitTransparency")
	void damascium$freeTargets();

	@Accessor("entityEffect")
	PostChain damascium$outline();

	@Accessor("entityEffect")
	void damascium$outline(PostChain chain);

	@Accessor("entityTarget")
	void damascium$outlineTarget(RenderTarget target);
}
