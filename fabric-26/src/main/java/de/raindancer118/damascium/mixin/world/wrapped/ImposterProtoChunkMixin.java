package de.raindancer118.damascium.mixin.world.wrapped;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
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
	private ImposterProtoChunkMixin(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height, PalettedContainerFactory containers,
			BlendingData blending) {
		super(pos, upgrade, height, containers, blending);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$shareSections(CallbackInfo ci, @Local(argsOnly = true) LevelChunk wrapped) {
		System.arraycopy(wrapped.getSections(), 0, sections, 0, sections.length);
	}
}
