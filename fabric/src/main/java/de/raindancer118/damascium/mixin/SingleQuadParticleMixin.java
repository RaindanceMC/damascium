package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft draws every particle, no matter where the player looks. */
@Mixin(SingleQuadParticle.class)
abstract class SingleQuadParticleMixin extends Particle {
	private SingleQuadParticleMixin(ClientLevel level, double x, double y, double z) {
		super(level, x, y, z);
	}

	@Shadow
	public abstract float getQuadSize(float partialTick);

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$skip(VertexConsumer consumer, Camera camera, float partialTick, CallbackInfo ci) {
		var engine = Engine.current();
		// The corners are the square root of two times the size away
		if (engine != null && camera == Minecraft.getInstance().gameRenderer.getMainCamera()
				&& !engine.mayShow(Mth.lerp(partialTick, xo, x), Mth.lerp(partialTick, yo, y), Mth.lerp(partialTick, zo, z),
						1.42F * Math.abs(getQuadSize(partialTick)))) {
			ci.cancel();
		}
	}
}
