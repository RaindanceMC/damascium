package de.raindancer118.damascium.mixin.preview;

import java.util.Map;
import java.util.Queue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** All particles of the world, which wait while the preview has its own. */
@Mixin(ParticleEngine.class)
public interface ParticleEngineAccessor {
	@Accessor("particles")
	Map<ParticleRenderType, Queue<Particle>> damascium$particles();

	@Accessor("particlesToAdd")
	Queue<Particle> damascium$waiting();

	@Accessor("trackingEmitters")
	Queue<TrackingEmitter> damascium$emitters();

	@Accessor("level")
	ClientLevel damascium$level();

	@Accessor("level")
	void damascium$level(ClientLevel level);
}
