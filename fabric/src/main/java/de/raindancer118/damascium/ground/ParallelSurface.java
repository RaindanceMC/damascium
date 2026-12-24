package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.CanyonWorldCarver;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.CaveWorldCarver;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.NetherWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;

/**
 * Decides which chunks may get their surface and caves on any processor core, where Minecraft does one chunk after the other. This needs
 * rules and caves that only touch their own chunk, which is certain for Minecraft's but not for those of a mod. Theorem 6 of
 * docs/proof/ground.md.
 */
public final class ParallelSurface {
	static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(ChunkStatusTasks.class, "damascium$aside")
			&& Stream.concat(Arrays.stream(SurfaceRules.class.getDeclaredClasses()),
					Stream.of(NoiseBasedChunkGenerator.class, SurfaceSystem.class, SurfaceRules.class, CarvingContext.class,
							ConfiguredWorldCarver.class, WorldCarver.class, CaveWorldCarver.class, NetherWorldCarver.class,
							CanyonWorldCarver.class))
					.noneMatch(ForeignMixins::isIn)
			&& Stream.of(BuiltInRegistries.CARVER, BuiltInRegistries.MATERIAL_RULE, BuiltInRegistries.MATERIAL_CONDITION)
					.allMatch(ParallelSurface::hasOnlyVanillaEntries);

	private ParallelSurface() {}

	private static boolean hasOnlyVanillaEntries(Registry<?> registry) {
		return registry.keySet().stream().allMatch(name -> name.getNamespace().equals("minecraft"));
	}

	public static boolean isPossible(WorldGenContext world, ChunkAccess chunk) {
		return IS_UNCHANGED && world.generator().getClass() == NoiseBasedChunkGenerator.class
				&& chunk instanceof ProtoChunk young && !(chunk instanceof ImposterProtoChunk) && !young.isUpgrading()
				&& chunk.noiseChunk != null
				&& !world.level().getChunkSource().chunkMap.isOldChunkAround(chunk.getPos(), Blender.HEIGHT_BLENDING_RANGE_CHUNKS);
	}
}
