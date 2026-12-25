package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ground.GuessedLand;
import de.raindancer118.damascium.ground.GuessedSurface;
import de.raindancer118.damascium.ground.GuessedTrees;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** What {@link Sketch} draws in a world on this computer: the ground that its generator will make, and the trees of each biome. */
final class UnseenLand implements Sketch.Land {
	/** The same for all threads. */
	private static final class Grounds {
		private final ChunkBlocks.World world;
		private final GuessedSurface surface;
		private final GuessedTrees trees = new GuessedTrees();
		private final ConcurrentHashMap<Holder<Biome>, Integer> numbers = new ConcurrentHashMap<>();
		private final CopyOnWriteArrayList<Sketch.Ground> all = new CopyOnWriteArrayList<>();

		Grounds(ChunkBlocks.World world, GuessedSurface surface) {
			this.world = world;
			this.surface = surface;
		}

		/** @param land where to look, around these blocks */
		int number(Holder<Biome> biome, GuessedLand land, int blockX, int blockZ) {
			var number = numbers.get(biome);
			return number == null ? numbers.computeIfAbsent(biome, missing -> add(missing, land, blockX, blockZ)) : number;
		}

		private int add(Holder<Biome> biome, GuessedLand land, int blockX, int blockZ) {
			var cover = surface.of(biome, land, blockX, blockZ);
			synchronized (all) {
				all.add(new Sketch.Ground(world.number(biome), Block.getId(cover.top()), Block.getId(cover.soil()),
						Block.getId(cover.rock()), Block.getId(cover.bed()), trees(trees.of(biome))));
				return all.size() - 1;
			}
		}

		/** As many as there is room for if each of them stands in some square, wherever others are. */
		private static List<Sketch.Tree> trees(List<GuessedTrees.Kind> kinds) {
			float perChunk = (float) kinds.stream().mapToDouble(GuessedTrees.Kind::perChunk).sum();
			float share = 1 - (float) Math.exp(-perChunk * Sketch.SPACING * Sketch.SPACING / (ChunkScan.SIDE * ChunkScan.SIDE));
			return kinds.stream().map(kind -> new Sketch.Tree(Block.getId(kind.log()), Block.getId(kind.leaves()),
					share * kind.perChunk() / perChunk, kind.shapes())).toList();
		}
	}

	private final GuessedLand land;
	private final Grounds grounds;
	private final int bottom;

	private UnseenLand(GuessedLand land, Grounds grounds, int bottom) {
		this.land = land;
		this.grounds = grounds;
		this.bottom = bottom;
	}

	/** @return empty if the world is not made of noise and water, as those of Minecraft with a sky are */
	static Optional<Sketch.World> of(ServerLevel level, ChunkBlocks.World world) {
		if (!Settings.get().sketches || !world.hasSky()
				|| !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)
				|| !generator.generatorSettings().value().defaultFluid().is(Blocks.WATER)) {
			return Optional.empty();
		}
		var settings = generator.generatorSettings().value();
		var random = level.getChunkSource().randomState();
		var surface = new GuessedSurface(generator, random, level, level.registryAccess().registryOrThrow(Registries.BIOME));
		var grounds = new Grounds(world, surface);
		int bottom = level.getMinBuildHeight();
		return Optional.of(new Sketch.World(
				() -> new UnseenLand(new GuessedLand(settings, random, generator.getBiomeSource()), grounds, bottom), grounds.all::get,
				id(Blocks.WATER), id(Blocks.SNOW), id(Blocks.ICE), settings.seaLevel() - bottom));
	}

	@Override
	public long at(int blockX, int blockZ) {
		int height = land.height(blockX, blockZ);
		var biome = land.biome(blockX, height, blockZ);
		boolean isSnowy = biome.value().coldEnoughToSnow(new BlockPos(blockX, height, blockZ));
		return Sketch.place(Math.clamp(height - bottom, 1, Run.MOST_HEIGHT), isSnowy, grounds.number(biome, land, blockX, blockZ));
	}

	private static int id(Block block) {
		return Block.getId(block.defaultBlockState());
	}
}
