package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.StructureReach;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only goes through the pieces of structures where one of them is near enough to matter. Theorem 14 of docs/proof/ground.md. */
@Mixin(Beardifier.class)
abstract class BeardifierMixin implements StructureReach.Owner {
	/** Of the cells that remember the last answer. Usually those of the noise, so that a whole one shares it. */
	@Unique
	private static final int DAMASCIUM$WIDTH_BITS = 2;
	@Unique
	private static final int DAMASCIUM$HEIGHT_BITS = 3;

	@Unique
	private StructureReach damascium$reach;
	/** At first none that exists. */
	@Unique
	private int damascium$x = Integer.MAX_VALUE;
	@Unique
	private int damascium$y;
	@Unique
	private int damascium$z;
	@Unique
	private boolean damascium$isNear;

	/** Made when somebody asks for the first time, since many chunks are far from any structure. */
	@Override
	public StructureReach damascium$reach() {
		if (damascium$reach == null) {
			damascium$reach = StructureReach.of((Beardifier) (Object) this);
		}
		return damascium$reach;
	}

	@Inject(method = "compute", at = @At("HEAD"), cancellable = true)
	private void damascium$skipFarAway(DensityFunction.FunctionContext place, CallbackInfoReturnable<Double> cir) {
		int x = place.blockX() >> DAMASCIUM$WIDTH_BITS;
		int y = place.blockY() >> DAMASCIUM$HEIGHT_BITS;
		int z = place.blockZ() >> DAMASCIUM$WIDTH_BITS;
		if (x != damascium$x || y != damascium$y || z != damascium$z) {
			damascium$x = x;
			damascium$y = y;
			damascium$z = z;
			damascium$isNear = damascium$reach().touches(x << DAMASCIUM$WIDTH_BITS, y << DAMASCIUM$HEIGHT_BITS, z << DAMASCIUM$WIDTH_BITS,
					1 << DAMASCIUM$WIDTH_BITS, 1 << DAMASCIUM$HEIGHT_BITS);
		}
		if (!damascium$isNear) {
			cir.setReturnValue(0.0);
		}
	}
}
