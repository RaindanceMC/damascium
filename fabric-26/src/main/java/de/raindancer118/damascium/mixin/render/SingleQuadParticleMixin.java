package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft leaves out what is behind the player, but not what is behind walls. */
@Mixin(SingleQuadParticle.class)
abstract class SingleQuadParticleMixin extends Particle {
	private SingleQuadParticleMixin(ClientLevel level, double x, double y, double z) {
		super(level, x, y, z);
	}

	@Shadow
	public abstract float getQuadSize(float partialTicks);

	@Inject(method = "extract", at = @At("HEAD"), cancellable = true)
	private void damascium$skip(QuadParticleRenderState into, Camera camera, float partialTicks, CallbackInfo ci) {
		var engine = Engine.current();
		// The corners are the square root of two times the size away
		if (engine != null && camera == Game.camera(Minecraft.getInstance())
				&& !engine.mayShow(Mth.lerp(partialTicks, xo, x), Mth.lerp(partialTicks, yo, y), Mth.lerp(partialTicks, zo, z),
						1.42F * Math.abs(getQuadSize(partialTicks)))) {
			ci.cancel();
		}
	}
}
