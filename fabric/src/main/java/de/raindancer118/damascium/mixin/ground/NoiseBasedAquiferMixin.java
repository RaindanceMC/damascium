package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ground.AquiferLevels;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lets all aquifers of a world share the levels of their fluids, because neighbouring chunks compute the same ones again. */
@Mixin(Aquifer.NoiseBasedAquifer.class)
abstract class NoiseBasedAquiferMixin implements AquiferLevels.User {
	@Shadow
	@Final
	private NoiseChunk noiseChunk;
	@Unique
	private AquiferLevels damascium$aquiferLevels;

	@Override
	public void damascium$setAquiferLevels(AquiferLevels levels) {
		damascium$aquiferLevels = levels;
	}

	@WrapOperation(
			method = "getAquiferStatus",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/Aquifer$NoiseBasedAquifer;computeFluid(III)Lnet/minecraft/world/level/levelgen/Aquifer$FluidStatus;"))
	private Aquifer.FluidStatus damascium$findShared(Aquifer.NoiseBasedAquifer aquifer, int x, int y, int z,
			Operation<Aquifer.FluidStatus> original) {
		if (damascium$aquiferLevels == null) {
			return original.call(aquifer, x, y, z);
		}
		boolean isStored = AquiferLevels.isStored(noiseChunk, x, z);
		var fluid = damascium$aquiferLevels.get(x, y, z, isStored);
		if (fluid == null) {
			fluid = original.call(aquifer, x, y, z);
			damascium$aquiferLevels.put(x, y, z, isStored, fluid);
		}
		return fluid;
	}
}
