package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What particles look like, for the ones of the preview. */
@Mixin(ParticleEngine.class)
public interface ParticleEngineAccessor {
	@Accessor("resourceManager")
	ParticleResources damascium$resources();
}
