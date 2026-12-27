package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.sharing.Containers;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;

/** Chunks that wrap a finished one have sections of their own in Minecraft, and only one method reads them. */
class WrappedTest {
	/** Since 26.2. */
	private static final String READS_THEM = "collectBiomesInPalette";

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static ClassNode read(Class<?> type) throws IOException {
		var node = new ClassNode();
		try (var bytes = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
			new ClassReader(bytes).accept(node, 0);
		}
		return node;
	}

	/** In Minecraft's own code: whatever touches the field is a constructor, or a method that the wrapper replaces without touching it. */
	@Test
	void nobodyElseReadsThem() throws IOException {
		var wrapper = read(ImposterProtoChunk.class);
		int found = 0;
		for (var type : List.of(ChunkAccess.class, ProtoChunk.class, ImposterProtoChunk.class)) {
			for (var method : read(type).methods) {
				for (var instruction : method.instructions) {
					if (instruction instanceof FieldInsnNode field && field.desc.equals(Type.getDescriptor(LevelChunkSection[].class))) {
						found++;
						assertFalse(type == ImposterProtoChunk.class, method.name);
						assertTrue(method.name.equals("<init>") || method.name.equals(READS_THEM)
								|| wrapper.methods.stream().anyMatch(own -> own.name.equals(method.name) && own.desc.equals(method.desc)
										&& (own.access & Opcodes.ACC_SYNTHETIC) == 0),
								type + " " + method.name);
					}
				}
			}
		}
		assertTrue(found > 3, "" + found);
	}

	private static LevelChunk finished(LevelChunkSection[] sections, ServerLevel level) {
		var chunk = Bare.make(LevelChunk.class);
		Bare.put(chunk, ChunkAccess.class, ChunkPos.class, new ChunkPos(3, 4));
		Bare.put(chunk, ChunkAccess.class, LevelHeightAccessor.class, Chunks.HEIGHT);
		Bare.put(chunk, ChunkAccess.class, LevelChunkSection[].class, sections);
		Bare.put(chunk, LevelChunk.class, Level.class, level);
		return chunk;
	}

	private static ImposterProtoChunk wrap(LevelChunk chunk) throws ReflectiveOperationException {
		// Older versions also want to know whether it can be written to
		var make = ImposterProtoChunk.class.getDeclaredConstructors()[0];
		return (ImposterProtoChunk) (make.getParameterCount() == 1 ? make.newInstance(chunk) : make.newInstance(chunk, false));
	}

	@Test
	void theWrapperHasThoseOfTheChunkInside() throws ReflectiveOperationException {
		var sections = Chunks.random(new Random(34), 3, 4, 0.5).getSections();
		// It does not know how to make containers, which is what Minecraft would do here
		var wrapper = wrap(finished(sections, Bare.make(ServerLevel.class)));
		var field = Arrays.stream(ChunkAccess.class.getDeclaredFields()).filter(any -> any.getType() == LevelChunkSection[].class)
				.findFirst().orElseThrow();
		field.setAccessible(true);
		var own = (LevelChunkSection[]) field.get(wrapper);
		assertEquals(sections.length, own.length);
		for (int i = 0; i < own.length; i++) {
			assertSame(sections[i], own[i]);
			assertSame(sections[i], wrapper.getSection(i));
		}
	}

	private static Set<Object> biomes(ChunkAccess chunk) throws ReflectiveOperationException {
		var found = new HashSet<>();
		ChunkAccess.class.getMethod(READS_THEM, Set.class).invoke(chunk, found);
		return found;
	}

	/** Minecraft decides by them what may grow in the land beside, and does not hear of those inside. */
	@Test
	void theWrapperTellsTheBiomesMinecraftTells() throws ReflectiveOperationException {
		assumeTrue(Arrays.stream(ChunkAccess.class.getMethods()).anyMatch(method -> method.getName().equals(READS_THEM)));
		var biomes = UnpackedChunkTest.biomes();
		var containers = Containers.factory(biomes);
		var inside = biomes.getOrThrow(Biomes.DESERT);
		var sections = new LevelChunkSection[Chunks.HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(containers);
			Containers.fill(sections[i], () -> inside);
		}
		var level = Bare.make(ServerLevel.class);
		Bare.put(level, Level.class, PalettedContainerFactory.class, containers);
		var chunk = finished(sections, level);
		assertTrue(biomes(chunk).contains(inside));
		var empty = new ProtoChunk(new ChunkPos(3, 4), UpgradeData.EMPTY, Chunks.HEIGHT, containers, null);
		assertEquals(Set.of(biomes.getOrThrow(Biomes.PLAINS)), biomes(empty));
		assertEquals(biomes(empty), biomes(wrap(chunk)));
	}
}
