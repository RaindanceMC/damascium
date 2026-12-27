package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.SharedNoises;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Finds the biomes for the 128 strongholds of a world in less than half of the time, by computing each noise once per place. */
@Mixin(BiomeSource.class)
abstract class BiomeSourceMixin {
	@ModifyVariable(
			method = "findBiomeHorizontal(IIIIILjava/util/function/Predicate;Lnet/minecraft/util/RandomSource;ZLnet/minecraft/world/level/biome/Climate$Sampler;)Lcom/mojang/datafixers/util/Pair;",
			at = @At("HEAD"),
			argsOnly = true)
	private Climate.Sampler damascium$share(Climate.Sampler climate) {
		return SharedNoises.in(climate);
	}
}
