package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.Lately;
import de.raindancer118.damascium.sharing.Containers;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A chunk that was unpacked on the way is the one Minecraft would have read. */
class UnpackedChunkTest {
	private static ChunkPos place;
	private static MappedRegistry<Biome> biomes;
	private static List<Holder<Biome>> kinds;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		place = new ChunkPos(3, -7);
		biomes = biomes();
		kinds = new ArrayList<>(biomes.listElements().toList());
	}

	/** @return Minecraft's */
	static MappedRegistry<Biome> biomes() {
		var all = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
		Given.registries().lookupOrThrow(Registries.BIOME).listElements()
				.forEach(biome -> Registry.register(all, biome.key(), biome.value()));
		all.freeze();
		return all;
	}

	/** Nothing but its height and what its chunks are made of. */
	static ClientLevel level(Registry<Biome> biomes) throws ReflectiveOperationException {
		var level = Bare.make(ClientLevel.class);
		Bare.put(level, Level.class, "dimensionTypeRegistration",
				Given.registries().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD));
		Bare.put(level, Level.class, "palettedContainerFactory", Containers.factory(biomes));
		return level;
	}

	private static ClientboundLevelChunkPacketData random(Random random, Level level) {
		var chunk = new LevelChunk(level, place);
		for (var section : chunk.getSections()) {
			int blocks = random.nextInt(3) == 0 ? 0 : random.nextInt(3000), some = 1 + random.nextInt(random.nextBoolean() ? 12 : 400);
			for (int i = 0; i < blocks; i++) {
				var state = Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(some) * 31 % Block.BLOCK_STATE_REGISTRY.size());
				// Those would want more of a level than there is
				section.setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16),
						state.hasBlockEntity() ? Blocks.WATER.defaultBlockState() : state, false);
			}
			int around = random.nextInt(kinds.size()), many = 1 + random.nextInt(random.nextBoolean() ? 2 : 20);
			Containers.fill(section, () -> kinds.get((around + random.nextInt(many)) % kinds.size()));
		}
		Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
		return new ClientboundLevelChunkPacketData(chunk);
	}

	private static void same(LevelChunk expected, LevelChunk actual) {
		var pos = new BlockPos.MutableBlockPos();
		for (int y = expected.getMinY(); y <= expected.getMaxY(); y++) {
			for (int i = 0; i < 256; i++) {
				pos.set(place.getMinBlockX() + (i & 15), y, place.getMinBlockZ() + (i >> 4));
				assertSame(expected.getBlockState(pos), actual.getBlockState(pos));
				assertSame(Containers.biome(expected, pos.getX(), y, pos.getZ()), Containers.biome(actual, pos.getX(), y, pos.getZ()));
			}
		}
		for (int i = 0; i < 256; i++) {
			assertEquals(expected.getSkyLightSources().getLowestSourceY(i & 15, i >> 4),
					actual.getSkyLightSources().getLowestSourceY(i & 15, i >> 4));
		}
		for (int i = 0; i < expected.getSections().length; i++) {
			var one = expected.getSection(i);
			var two = actual.getSection(i);
			assertEquals(one.hasOnlyAir(), two.hasOnlyAir());
			assertEquals(Lately.hasFluid(one), Lately.hasFluid(two));
			assertEquals(one.isRandomlyTickingBlocks(), two.isRandomlyTickingBlocks());
			assertEquals(one.isRandomlyTickingFluids(), two.isRandomlyTickingFluids());
		}
		assertEquals(expected.getHeightmaps().size(), actual.getHeightmaps().size());
		for (var heightmap : expected.getHeightmaps()) {
			assertArrayEquals(heightmap.getValue().getRawData(), actual.getOrCreateHeightmapUnprimed(heightmap.getKey()).getRawData());
		}
	}

	@Test
	void isWhatMinecraftWouldHaveRead() throws ReflectiveOperationException {
		var level = level(biomes);
		var random = new Random(26);
		for (int round = 0; round < 12; round++) {
			var data = random(random, level);
			var expected = new LevelChunk(level, place);
			Given.unpack(expected, data);

			UnpackedChunk.unpack(data, level, place);
			UnpackedChunk.begin(data);
			var chunk = UnpackedChunk.take(level, new ChunkPos(place.x(), place.z()));
			assertNotNull(chunk);
			assertNull(UnpackedChunk.take(level, place), "only once");
			UnpackedChunk.end();
			Given.unpack(chunk, data);
			same(expected, chunk);

			// The next packet for the same chunk is read by itself
			var next = random(random, level);
			Given.unpack(expected, next);
			Given.unpack(chunk, next);
			same(expected, chunk);
		}
	}

	@Test
	void onlyForTheRightPlace() throws ReflectiveOperationException {
		var level = level(biomes);
		var data = random(new Random(4), level);
		UnpackedChunk.unpack(data, level, place);
		UnpackedChunk.begin(data);
		assertNull(UnpackedChunk.take(level, new ChunkPos(3, 7)));
		UnpackedChunk.unpack(data, level, place);
		UnpackedChunk.begin(data);
		assertNull(UnpackedChunk.take(level(biomes), place));
		UnpackedChunk.end();
	}
}
