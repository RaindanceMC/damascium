package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** While the preview is drawn, its renderer takes the place of the one for the world. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Mutable
	@Accessor("levelRenderer")
	void damascium$levelRenderer(LevelRenderer renderer);
}
