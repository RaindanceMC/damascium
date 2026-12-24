package de.raindancer118.damascium.mixin.batch;

import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives access to the colours that items are drawn with. */
@Mixin(ItemRenderer.class)
public interface ItemRendererAccessor {
	@Accessor("itemColors")
	ItemColors damascium$colors();
}
