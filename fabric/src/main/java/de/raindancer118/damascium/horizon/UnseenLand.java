package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ground.GuessedLand;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** What {@link Sketch} draws in a world on this computer: the ground that its generator will make, and what usually grows in each biome. */
final class UnseenLand implements Sketch.Land {
	/** The same for all threads. */
	private static final class Grounds {
		private final ChunkBlocks.World world;
		private final ConcurrentHashMap<Holder<Biome>, Integer> numbers = new ConcurrentHashMap<>();
		private final CopyOnWriteArrayList<Sketch.Ground> all = new CopyOnWriteArrayList<>();

		Grounds(ChunkBlocks.World world) {
			this.world = world;
		}

		int number(Holder<Biome> biome) {
			var number = numbers.get(biome);
			return number == null ? numbers.computeIfAbsent(biome, this::add) : number;
		}

		private int add(Holder<Biome> biome) {
			synchronized (all) {
				all.add(ground(biome, world.number(biome)));
				return all.size() - 1;
			}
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
		var grounds = new Grounds(world);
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
		return Sketch.place(Math.clamp(height - bottom, 1, Run.MOST_HEIGHT), isSnowy, grounds.number(biome));
	}

	private static int id(Block block) {
		return Block.getId(block.defaultBlockState());
	}

	/** Names say more than tags, also about the biomes of most mods. */
	private static Sketch.Ground ground(Holder<Biome> biome, int number) {
		var name = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
		var top = Blocks.GRASS_BLOCK;
		var below = Blocks.STONE;
		if (biome.is(BiomeTags.IS_BADLANDS)) {
			top = Blocks.RED_SAND;
			below = Blocks.TERRACOTTA;
		} else if (biome.is(BiomeTags.IS_BEACH) || name.contains("desert") || name.contains("dune")) {
			top = Blocks.SAND;
			below = Blocks.SANDSTONE;
		} else if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || name.contains("gravel")) {
			top = Blocks.GRAVEL;
		} else if (name.contains("mushroom")) {
			top = Blocks.MYCELIUM;
		} else if (name.contains("mangrove")) {
			top = Blocks.MUD;
		} else if (name.contains("ston") || name.contains("peaks")) {
			top = Blocks.STONE;
		}
		return new Sketch.Ground(number, id(top), id(below), trees(biome, name));
	}

	private static Sketch.Tree trees(Holder<Biome> biome, String name) {
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return tree(Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, 14, 4.5F, name.contains("sparse") ? 0.12F : 0.8F);
		} else if (biome.is(BiomeTags.IS_TAIGA) || name.equals("grove")) {
			return new Sketch.Tree(id(Blocks.SPRUCE_LOG), id(Blocks.SPRUCE_LEAVES), name.contains("old_growth") ? 20 : 9, 3, true, 0.6F);
		} else if (name.contains("cherry")) {
			return tree(Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 9, 4.5F, 0.3F);
		} else if (name.contains("mangrove")) {
			return tree(Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES, 9, 4, 0.8F);
		} else if (name.contains("birch")) {
			return tree(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, name.contains("old_growth") ? 11 : 7, 2.5F, 0.8F);
		} else if (name.contains("dark")) {
			return tree(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, 8, 4.5F, 0.9F);
		} else if (biome.is(BiomeTags.IS_SAVANNA)) {
			return tree(Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES, 7, 3.5F, 0.06F);
		} else if (name.contains("swamp") || name.contains("wooded") || name.contains("windswept_forest")) {
			return tree(Blocks.OAK_LOG, Blocks.OAK_LEAVES, 7, 3, 0.4F);
		}
		return biome.is(BiomeTags.IS_FOREST) ? tree(Blocks.OAK_LOG, Blocks.OAK_LEAVES, 7, 2.7F, 0.75F) : null;
	}

	private static Sketch.Tree tree(Block log, Block leaves, int height, float radius, float share) {
		return new Sketch.Tree(id(log), id(leaves), height, radius, false, share);
	}
}
