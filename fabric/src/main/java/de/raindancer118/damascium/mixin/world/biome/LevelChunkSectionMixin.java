package de.raindancer118.damascium.mixin.world.biome;

import de.raindancer118.damascium.world.SingleBiome;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives new sections with only one biome a container for a single value, so that {@link SingleBiome} can see it at once. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin {
	@Shadow
	private PalettedContainerRO<Holder<Biome>> biomes;

	@Inject(method = "fillBiomesFromNoise", at = @At("RETURN"))
	private void damascium$simplifyBiomes(CallbackInfo ci) {
		biomes = SingleBiome.simplify(biomes);
	}
}
