package de.raindancer118.damascium.mixin.world.wrapped;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin {
	/** It gets those of the chunk inside, see docs/proof/world.md, theorem 34. */
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/core/Registry;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"))
	private void damascium$notForWrappers(Registry<Biome> biomes, LevelChunkSection[] sections, Operation<Void> fill) {
		if (!((Object) this instanceof ImposterProtoChunk)) {
			fill.call(biomes, sections);
		}
	}
}
