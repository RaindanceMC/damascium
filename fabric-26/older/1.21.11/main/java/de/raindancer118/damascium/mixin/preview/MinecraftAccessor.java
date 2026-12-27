package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** While the preview is drawn, its renderers take the place of those for the world. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Mutable
	@Accessor("gameRenderer")
	void damascium$gameRenderer(GameRenderer renderer);

	@Mutable
	@Accessor("levelRenderer")
	void damascium$levelRenderer(LevelRenderer renderer);

	@Mutable
	@Accessor("particleEngine")
	void damascium$particleEngine(ParticleEngine particles);

	@Accessor("cameraEntity")
	void damascium$cameraEntity(Entity entity);
}
