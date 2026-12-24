package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import sun.misc.Unsafe;

/** Chunks that wrap a finished one have sections of their own in Minecraft that nobody reads. */
class WrappedTest {
	private static ClassNode read(Class<?> type) throws IOException {
		var node = new ClassNode();
		try (var bytes = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
			new ClassReader(bytes).accept(node, 0);
		}
		return node;
	}

	/** In Minecraft's own code: whatever touches the field is a constructor, or a method that the wrapper replaces without touching it. */
	@Test
	void nobodyReadsThem() throws IOException {
		var wrapper = read(ImposterProtoChunk.class);
		int found = 0;
		for (var type : List.of(ChunkAccess.class, ProtoChunk.class, ImposterProtoChunk.class)) {
			for (var method : read(type).methods) {
				for (var instruction : method.instructions) {
					if (instruction instanceof FieldInsnNode field && field.desc.equals(Type.getDescriptor(LevelChunkSection[].class))) {
						found++;
						assertFalse(type == ImposterProtoChunk.class, method.name);
						assertTrue(method.name.equals("<init>")
								|| wrapper.methods.stream().anyMatch(own -> own.name.equals(method.name) && own.desc.equals(method.desc)
										&& (own.access & Opcodes.ACC_SYNTHETIC) == 0),
								type + " " + method.name);
					}
				}
			}
		}
		assertTrue(found > 3, "" + found);
	}

	@Test
	void theWrapperHasThoseOfTheChunkInside() throws ReflectiveOperationException {
		var sections = Chunks.random(new Random(34), 3, 4, 0.5).getSections();
		var theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
		theUnsafe.setAccessible(true);
		var unsafe = (Unsafe) theUnsafe.get(null);
		var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
		var level = unsafe.allocateInstance(ServerLevel.class);
		set(unsafe, Level.class, level, RegistryAccess.class, new RegistryAccess.ImmutableRegistryAccess(List.of(biomes)));
		var chunk = (LevelChunk) unsafe.allocateInstance(LevelChunk.class);
		set(unsafe, ChunkAccess.class, chunk, ChunkPos.class, new ChunkPos(3, 4));
		set(unsafe, ChunkAccess.class, chunk, LevelHeightAccessor.class, Chunks.HEIGHT);
		set(unsafe, ChunkAccess.class, chunk, LevelChunkSection[].class, sections);
		set(unsafe, LevelChunk.class, chunk, Level.class, level);
		// Minecraft would ask the registry for plains here, and there are none
		var wrapper = new ImposterProtoChunk(chunk, false);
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

	private static void set(Unsafe unsafe, Class<?> type, Object object, Class<?> kind, Object value) {
		var field = Arrays.stream(type.getDeclaredFields()).filter(any -> any.getType() == kind).findFirst().orElseThrow();
		unsafe.putObject(object, unsafe.objectFieldOffset(field), value);
	}
}
