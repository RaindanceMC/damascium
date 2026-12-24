package de.raindancer118.damascium.mixin.shading;

import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Opens the model and the layers of a renderer, to find out whether all of them are Minecraft's own. */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {
	@Accessor("model")
	EntityModel<?> damascium$model();

	@Accessor("layers")
	List<RenderLayer<?, ?>> damascium$layers();
}
