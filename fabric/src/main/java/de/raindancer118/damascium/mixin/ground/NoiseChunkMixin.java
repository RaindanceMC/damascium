package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ground.Rules;
import de.raindancer118.damascium.ground.Upwards;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseChunk.class)
abstract class NoiseChunkMixin implements Rules {
	@Unique
	private DensityFunction damascium$density;
	@Unique
	private DensityFunction damascium$toggle;

	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
	private DensityFunction damascium$keepDensity(DensityFunction density) {
		damascium$density = density;
		return density;
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/levelgen/OreVeinifier;create(Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;)Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;"))
	private NoiseChunk.BlockStateFiller damascium$keepToggle(DensityFunction toggle, DensityFunction ridged, DensityFunction gap, PositionalRandomFactory random,
			Operation<NoiseChunk.BlockStateFiller> original) {
		damascium$toggle = toggle;
		return original.call(toggle, ridged, gap, random);
	}

	@ModifyReturnValue(method = "wrapNew", at = @At("RETURN"))
	private DensityFunction damascium$upwards(DensityFunction function) {
		return Upwards.of(function);
	}

	@Override
	public DensityFunction damascium$density() {
		return damascium$density;
	}

	@Override
	public DensityFunction damascium$toggle() {
		return damascium$toggle;
	}
}
