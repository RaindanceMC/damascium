package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.ground.ParallelFeatures;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Features of other mods still come one after the other. */
@Mixin(ConfiguredFeature.class)
abstract class ConfiguredFeatureMixin {
	@Shadow
	@Final
	private Feature<?> feature;

	@WrapMethod(method = "place")
	private boolean damascium$oneAfterTheOther(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos,
			Operation<Boolean> original) {
		var lock = ParallelFeatures.lock(feature, level);
		if (lock == null) {
			return original.call(level, generator, random, pos);
		}
		synchronized (lock) {
			return original.call(level, generator, random, pos);
		}
	}
}
