package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ChunkBlocksTest {
	private static final int BOTTOM = -4;
	private static final int[] KINDS = {1, 2, 14, 40, 200, 700};

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Makes everything anew, as the player and the server do each for themselves, even in the same game. */
	private static Registry<Biome> biomes(boolean isReversed) {
		var all = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		var elements = new ArrayList<>(VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().toList());
		(isReversed ? elements.reversed() : elements).forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return all.freeze();
	}

	@Test
	void biomesOfTheServerAreKnownByTheirName() {
		var ours = biomes(false);
		var servers = biomes(true);
		var world = new ChunkBlocks.World(ours, 0, true, -4, 24);

		for (var biome : servers.holders().toList()) {
			assertNotSame(ours.getOrThrow(biome.key()), biome.value());
			assertEquals(biome.key(), ours.getHolder(world.number(biome)).orElseThrow().key());
		}
	}

	@Test
	void ourOwnBiomesKeepTheirNumbers() {
		var ours = biomes(false);
		var world = new ChunkBlocks.World(ours, 0, true, -4, 24);

		for (var biome : ours.holders().toList()) {
			assertEquals(ours.getId(biome.value()), world.number(biome));
		}
	}

	/** @return a chunk as it is stored, with so many different blocks and biomes in each of its sections */
	private static CompoundTag chunk(Registry<Biome> biomes, Random random, int... kinds) {
		var sections = new ListTag();
		for (int i = 0; i < kinds.length; i++) {
			var blocks = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
					PalettedContainer.Strategy.SECTION_STATES);
			var places = new PalettedContainer<Holder<Biome>>(biomes.asHolderIdMap(), biomes.getHolderOrThrow(Biomes.PLAINS),
					PalettedContainer.Strategy.SECTION_BIOMES);
			for (int block = 0; block < Layers.BLOCKS; block++) {
				blocks.set(block & 15, block >> 8, block >> 4 & 15, Block.stateById(31 * random.nextInt(kinds[i])));
			}
			for (int cell = 0; cell < 64; cell++) {
				places.set(cell & 3, cell >> 4, cell >> 2 & 3, biomes.getHolder(random.nextInt(1 + kinds[i] / 16)).orElseThrow());
			}
			var section = new CompoundTag();
			section.putByte("Y", (byte) (BOTTOM + i));
			section.put("block_states", ChunkSerializer.BLOCK_STATE_CODEC.encodeStart(NbtOps.INSTANCE, blocks).getOrThrow());
			section.put("biomes", ChunkSerializer.makeBiomeCodec(biomes).encodeStart(NbtOps.INSTANCE, places).getOrThrow());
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

	/** From one kind of block up to so many that their numbers are those of all blocks. */
	@Test
	void sixteenLayersAtOnceAreTheSameBlocks() {
		var biomes = biomes(false);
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

	@Test
	void biomesAreThoseOfMinecraft() {
		var biomes = biomes(false);
		var world = new ChunkBlocks.World(biomes, 5, true, BOTTOM, KINDS.length);
		var tag = chunk(biomes, new Random(4), KINDS);
		var chunk = ChunkBlocks.of(tag, world).orElseThrow();
		var codec = ChunkSerializer.makeBiomeCodec(biomes);
		var cells = tag.getList("sections", Tag.TAG_COMPOUND).stream()
				.map(section -> codec.parse(NbtOps.INSTANCE, ((CompoundTag) section).get("biomes")).getOrThrow()).toList();
		var minecraft = new BiomeManager((x, y, z) -> {
			int height = Math.clamp(y - 4 * BOTTOM, 0, 4 * KINDS.length - 1);
			return cells.get(height / 4).get(Math.clamp(x + 12, 0, 3), height % 4, Math.clamp(z - 28, 0, 3));
		}, 5);

		for (int y = 0; y < 16 * KINDS.length; y += 3) {
			for (int column = 0; column < 256; column++) {
				var place = new BlockPos(column % 16 - 48, 16 * BOTTOM + y, column / 16 + 112);
				assertEquals(biomes.getId(minecraft.getBiome(place).value()), chunk.biome(column % 16, y, column / 16));
			}
		}
	}
}
