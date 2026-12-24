package de.raindancer118.damascium.mixin.world.roll;

import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.RandomTickSections;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives every chunk of the server its {@link RandomTickSections}, unless another mod changes the class of the sections. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin implements RandomTickSections.Chunk {
	@Unique
	private static final boolean damascium$ARE_SECTIONS_UNCHANGED = !ForeignMixins.isIn(LevelChunkSection.class);
	@Unique
	private RandomTickSections damascium$randomTickSections;

	@Override
	public RandomTickSections damascium$randomTickSections() {
		return damascium$randomTickSections;
	}

	@Inject(
			method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/UpgradeData;Lnet/minecraft/world/ticks/LevelChunkTicks;Lnet/minecraft/world/ticks/LevelChunkTicks;J[Lnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;Lnet/minecraft/world/level/levelgen/blending/BlendingData;)V",
			at = @At("RETURN"))
	private void damascium$trackSections(Level level, ChunkPos pos, UpgradeData upgrades, LevelChunkTicks<?> blocks,
			LevelChunkTicks<?> fluids,
			long inhabited, LevelChunkSection[] given, LevelChunk.PostLoadProcessor load, BlendingData blending, CallbackInfo ci) {
		var sections = ((LevelChunk) (Object) this).getSections();
		if (damascium$ARE_SECTIONS_UNCHANGED && level instanceof ServerLevel && RandomTickSections.fits(sections)) {
			damascium$randomTickSections = new RandomTickSections(sections);
		}
	}
}
