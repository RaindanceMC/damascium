package de.raindancer118.damascium.mixin.world.wrapped;

import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the wrapper around a finished chunk the sections of the chunk inside. Theorem 34 of docs/proof/world.md. */
@Mixin(ImposterProtoChunk.class)
abstract class ImposterProtoChunkMixin extends ProtoChunk {
	private ImposterProtoChunkMixin(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height, Registry<Biome> biomes,
			BlendingData blending) {
		super(pos, upgrade, height, biomes, blending);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$shareSections(LevelChunk wrapped, boolean allowsWrites, CallbackInfo ci) {
		System.arraycopy(wrapped.getSections(), 0, sections, 0, sections.length);
	}
}
