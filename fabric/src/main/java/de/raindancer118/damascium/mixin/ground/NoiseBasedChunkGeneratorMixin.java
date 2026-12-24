package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ground.BiomeColumns;
import de.raindancer118.damascium.ground.NoiseFill;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills new chunks with {@link NoiseFill} and their biomes with {@link BiomeColumns}, and frees the noise after its last use. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	@Final
	private Holder<NoiseGeneratorSettings> settings;
	@Shadow
	@Final
	private Supplier<Aquifer.FluidPicker> globalFluidPicker;

	@Shadow
	private native NoiseChunk createNoiseChunk(ChunkAccess chunk, StructureManager structures, Blender blender, RandomState random);

	@WrapMethod(method = "doFill")
	private ChunkAccess damascium$fill(Blender blender, StructureManager structures, RandomState random, ChunkAccess chunk, int bottom,
			int cells, Operation<ChunkAccess> original) {
		var noise = chunk.getOrCreateNoiseChunk(any -> createNoiseChunk(any, structures, blender, random));
		if (!NoiseFill.isPossible(noise, chunk, settings.value())) {
			return original.call(blender, structures, random, chunk, bottom, cells);
		}
		new NoiseFill(noise, chunk, settings.value(), globalFluidPicker.get(), bottom, cells).fill();
		return chunk;
	}

	@WrapOperation(
			method = "doCreateBiomes",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/ChunkAccess;fillBiomesFromNoise(Lnet/minecraft/world/level/biome/BiomeResolver;Lnet/minecraft/world/level/biome/Climate$Sampler;)V"))
	private void damascium$fillBiomesByColumns(ChunkAccess chunk, BiomeResolver biomes, Climate.Sampler climate, Operation<Void> original) {
		var columns = BiomeColumns.of(biomes, climate, chunk.getPos());
		if (columns == null) {
			original.call(chunk, biomes, climate);
		} else {
			original.call(chunk, columns, climate);
			columns.storeLastResult();
		}
	}

	/** The caves are the last to ask for the noise, so its memory can go. */
	@Inject(method = "applyCarvers", at = @At("RETURN"))
	private void damascium$forgetNoise(CallbackInfo done, @Local(argsOnly = true) ChunkAccess chunk) {
		chunk.noiseChunk = null;
	}

	/**
	 * Changes nothing. It marks the method, so that {@link NoiseFill} can see if another mod changes it too: which fluid belongs to a
	 * height must not depend on the place.
	 */
	@ModifyReturnValue(method = "createFluidPicker", at = @At("RETURN"))
	private static Aquifer.FluidPicker damascium$sameEverywhere(Aquifer.FluidPicker fluids) {
		return fluids;
	}
}
