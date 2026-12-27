package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.sharing.Containers;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Compared with what Minecraft says about the air at a place, and with the numbers it draws for one. */
class BiomeParticlesTest {
	private static MappedRegistry<Biome> biomes;
	private static List<Holder<Biome>> kinds;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		biomes = UnpackedChunkTest.biomes();
		kinds = new ArrayList<>(biomes.listElements().toList());
	}

	private static LevelChunk chunk() throws ReflectiveOperationException {
		return new LevelChunk(UnpackedChunkTest.level(biomes), new ChunkPos(3, -7));
	}

	/** The part of Minecraft's own that belongs to the biomes. */
	private static EnvironmentAttributeSystem.Builder ofBiomes(LevelChunk chunk) throws ReflectiveOperationException {
		var builder = EnvironmentAttributeSystem.builder();
		var add = Arrays.stream(EnvironmentAttributeSystem.class.getDeclaredMethods())
				.filter(method -> method.getName().equals("addBiomeLayer"))
				.findFirst().orElseThrow();
		add.setAccessible(true);
		add.invoke(null, builder, biomes, Containers.biomes(chunk));
		return builder;
	}

	private static BiomeParticles in(EnvironmentAttributeSystem.Builder attributes, LevelChunk chunk) {
		return new BiomeParticles(attributes.build(), (x, z) -> chunk);
	}

	@Test
	void sameAsMinecraft() throws ReflectiveOperationException {
		var random = new Random(35);
		int without = 0;
		int with = 0;
		for (int round = 0; round < 40; round++) {
			var chunk = chunk();
			for (var section : chunk.getSections()) {
				var some = random.ints(1 + random.nextInt(3), 0, kinds.size()).mapToObj(kinds::get).toList();
				Containers.fill(section, () -> some.get(random.nextInt(some.size())));
			}
			var system = ofBiomes(chunk).build();
			var particles = new BiomeParticles(system, (x, z) -> chunk);
			for (int i = 0; i < 5000; i++) {
				var pos = new BlockPos(48 + random.nextInt(16), random.nextInt(500) - 120, -112 + random.nextInt(16));
				boolean hasSome = !system.getValue(EnvironmentAttributes.AMBIENT_PARTICLES, pos).isEmpty();
				if (particles.mayHaveParticles(chunk, chunk.getSectionIndex(pos.getY()))) {
					with += hasSome ? 1 : 0;
				} else {
					assertFalse(hasSome, "there are some at " + pos);
					without++;
				}
			}
		}
		assertTrue(without > 100_000 && with > 5_000, without + " and " + with);
	}

	@Test
	void onlyTheNetherHasSome() throws ReflectiveOperationException {
		var chunk = chunk();
		var particles = in(ofBiomes(chunk), chunk);
		assertFalse(particles.mayHaveParticles(chunk, 3));
		Containers.fill(chunk.getSection(3), () -> biomes.getOrThrow(Biomes.CRIMSON_FOREST));
		assertTrue(particles.mayHaveParticles(chunk, 3));
		assertFalse(particles.mayHaveParticles(chunk, 4));
		assertFalse(in(EnvironmentAttributeSystem.builder(), chunk).mayHaveParticles(chunk, 3), "nobody asks the biomes");
	}

	@Test
	void whateverElseHasASayStaysWithMinecraft() throws ReflectiveOperationException {
		var chunk = chunk();
		var kind = EnvironmentAttributes.AMBIENT_PARTICLES;
		assertTrue(in(ofBiomes(chunk).addTimeBasedLayer(kind, (before, tick) -> before), chunk).mayHaveParticles(chunk, 3));
		assertTrue(in(ofBiomes(chunk).addPositionalLayer(kind, (before, pos, around) -> before), chunk).mayHaveParticles(chunk, 3));
		var everywhere = EnvironmentAttributeSystem.builder()
				.addConstantLayer(biomes.getOrThrow(Biomes.CRIMSON_FOREST).value().getAttributes());
		assertTrue(in(everywhere, chunk).mayHaveParticles(chunk, 3));
		assertTrue(in(ofBiomes(chunk), chunk).mayHaveParticles(Bare.make(EmptyLevelChunk.class), 3));
	}

	/** Above the world there is only air, so nothing but the drawing happens. */
	@Test
	void minecraftDrawsTheSameNumbers() throws ReflectiveOperationException {
		var chunk = chunk();
		var level = (ClientLevel) chunk.getLevel();
		Bare.put(level, ClientLevel.class, EnvironmentAttributeSystem.class, ofBiomes(chunk).build());
		var draws = new AmbientDraws(level, in(ofBiomes(chunk), chunk));
		for (int seed = 0; seed < 500; seed++) {
			var theirs = new LegacyRandomSource(seed);
			Bare.put(level, Level.class, RandomSource.class, theirs);
			var ours = new LegacyRandomSource(seed);
			for (int reach : new int[] {16, 32}) {
				level.doAnimateTick(50, 5000, -100, reach, new LegacyRandomSource(1), Blocks.BARRIER, new BlockPos.MutableBlockPos());
				assertTrue(draws.skip(ours, 50, 5000, -100, reach));
				assertEquals(theirs.seed.get(), ours.seed.get());
			}
		}
	}
}
