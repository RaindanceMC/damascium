package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.ground.SurfaceCover;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Puts the surface on new chunks with {@link SurfaceCover}. */
@Mixin(SurfaceSystem.class)
abstract class SurfaceSystemMixin {
	@Shadow
	@Final
	private BlockState defaultBlock;

	@WrapMethod(method = "buildSurface")
	private void damascium$cover(RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean isFlat,
			WorldGenerationContext world, ChunkAccess chunk, NoiseChunk noise, SurfaceRules.RuleSource rules, Operation<Void> original) {
		if (SurfaceCover.isPossible(chunk, defaultBlock)) {
			new SurfaceCover((SurfaceSystem) (Object) this, chunk).build(random, biomes, registry, isFlat, world, noise, rules);
		} else {
			original.call(random, biomes, registry, isFlat, world, chunk, noise, rules);
		}
	}
}
