package de.raindancer118.damascium.mixin.world.wrapped;

import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Tells of the one biome that Minecraft's empty sections would have. New land next to finished land depends on it. Theorem 34 of
 * docs/proof/world.md.
 */
@Mixin(ImposterProtoChunk.class)
abstract class BiomePaletteMixin extends ProtoChunk {
	@Shadow
	@Final
	private LevelChunk wrapped;

	private BiomePaletteMixin(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height, PalettedContainerFactory containers,
			BlendingData blending) {
		super(pos, upgrade, height, containers, blending);
	}

	@Override
	public Set<Holder<Biome>> collectBiomesInPalette(Set<Holder<Biome>> output) {
		output.add(wrapped.getLevel().palettedContainerFactory().defaultBiome());
		return output;
	}
}
