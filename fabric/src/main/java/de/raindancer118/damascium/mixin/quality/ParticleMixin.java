package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.helpers.Lamps;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Lets {@link Lamps} shine on rain drops, dust and smoke. */
@Mixin(Particle.class)
abstract class ParticleMixin {
	@Shadow
	protected double x;
	@Shadow
	protected double y;
	@Shadow
	protected double z;

	@ModifyReturnValue(method = "getLightColor", at = @At("RETURN"))
	private int damascium$lamps(int packed) {
		return Lamps.count() == 0 ? packed : Lamps.brighten(packed, x, y, z);
	}
}
