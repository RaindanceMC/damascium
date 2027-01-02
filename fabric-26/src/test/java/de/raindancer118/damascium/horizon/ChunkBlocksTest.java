package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;

class ChunkBlocksTest {
	private static final int BOTTOM = -4;
	private static final int[] KINDS = {1, 2, 14, 40, 200, 700};

	@Test
	void biomesOfTheServerAreKnownByTheirName() {
		var ours = AllBiomes.load(false);
		var servers = AllBiomes.load(true);
		var world = new ChunkBlocks.World(ours, 0, true, BOTTOM, 24);

		for (var biome : servers.listElements().toList()) {
			assertNotSame(ours.getValue(biome.key()), biome.value());
			assertEquals(biome.key(), ours.get(world.number(biome)).orElseThrow().key());
		}
	}

	@Test
	void ourOwnBiomesKeepTheirNumbers() {
		var ours = AllBiomes.load(false);
		var world = new ChunkBlocks.World(ours, 0, true, BOTTOM, 24);

		for (var biome : ours.listElements().toList()) {
			assertEquals(ours.getId(biome.value()), world.number(biome));
		}
	}

	/** @return a chunk as it is stored, with so many different blocks and biomes in each of its sections */
	static CompoundTag chunk(Registry<Biome> biomes, Random random, int... kinds) {
		var containers = ChunkBiomes.containers(biomes);
		var sections = new ListTag();
		for (int i = 0; i < kinds.length; i++) {
			var blocks = containers.createForBlockStates();
			var places = containers.createForBiomes();
			int side = Math.round((float) Math.cbrt(containers.biomeStrategy().entryCount()));
			for (int block = 0; block < Layers.BLOCKS; block++) {
				blocks.set(block & 15, block >> 8, block >> 4 & 15, Block.stateById(31 * random.nextInt(kinds[i])));
			}
			for (int cell = 0; cell < side * side * side; cell++) {
				places.set(cell % side, cell / side / side, cell / side % side,
						biomes.get(random.nextInt(1 + kinds[i] / 16)).orElseThrow());
			}
			var section = new CompoundTag();
			section.putByte("Y", (byte) (BOTTOM + i));
			section.put("block_states", containers.blockStatesContainerCodec().encodeStart(NbtOps.INSTANCE, blocks).getOrThrow());
			section.put("biomes", ChunkBiomes.codec(containers).encodeStart(NbtOps.INSTANCE, places).getOrThrow());
			sections.add(section);
		}
		var chunk = new CompoundTag();
		chunk.putString("Status", "minecraft:full");
		chunk.putBoolean("isLightOn", true);
		chunk.putInt("xPos", -3);
		chunk.putInt("zPos", 7);
		chunk.put("sections", sections);
		return chunk;
	}

	@Test
	void finishedChunksOfAllVersionsAreFound() {
		var biomes = AllBiomes.load(false);
		var world = new ChunkBlocks.World(biomes, 5, true, BOTTOM, KINDS.length);
		for (var name : List.of("Status", "status")) {
			var chunk = chunk(biomes, new Random(3), KINDS);
			chunk.remove("Status");
			assertTrue(ChunkBlocks.of(chunk, world).isEmpty());
			chunk.putString(name, "minecraft:features");
			assertTrue(ChunkBlocks.of(chunk, world).isEmpty(), name);
			chunk.putString(name, "minecraft:full");
			assertTrue(ChunkBlocks.of(chunk, world).isPresent(), name);
		}
	}

	/** From one kind of block up to so many that their numbers are those of all blocks. */
	@Test
	void sixteenLayersAtOnceAreTheSameBlocks() {
		var biomes = AllBiomes.load(false);
		var world = new ChunkBlocks.World(biomes, 5, true, BOTTOM, KINDS.length);
		var chunk = ChunkBlocks.of(chunk(biomes, new Random(3), KINDS), world).orElseThrow();
		var layers = new Layers();

		for (int section = 0; section < KINDS.length; section++) {
			chunk.read(section, layers);
			for (int i = 0; i < Layers.BLOCKS; i++) {
				int place = layers.count == 1 ? 0 : layers.blocks[i];
				assertEquals(chunk.state(i & 15, 16 * section + (i >> 8), i >> 4 & 15), layers.states[place]);
			}
		}
	}
}
