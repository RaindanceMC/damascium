package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.serialization.Lifecycle;
import de.raindancer118.damascium.Bare;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasureStructure;
import net.minecraft.world.level.storage.WorldData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A server that knows one kind of structure and nothing else. */
class StartsAheadTest {
	private static final WorldOptions OPTIONS = new WorldOptions(118, true, false);
	private static ServerLevel level;
	private static Structure structure;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		structure = new BuriedTreasureStructure(new Structure.StructureSettings(HolderSet.empty()));
		var structures = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
		Registry.register(structures, "treasure", structure);
		var server = Bare.make(DedicatedServer.class);
		Bare.put(server, MinecraftServer.class, LayeredRegistryAccess.class, new LayeredRegistryAccess<>(List.of(RegistryLayer.values()))
				.replaceFrom(RegistryLayer.WORLD, new RegistryAccess.ImmutableRegistryAccess(List.of(structures)).freeze()));
		// The seed is in one of these two, depending on the version
		Bare.put(server, MinecraftServer.class, WorldData.class, Proxy.newProxyInstance(StartsAheadTest.class.getClassLoader(),
				new Class<?>[] {WorldData.class}, (self, method, values) -> method.getReturnType() == WorldOptions.class ? OPTIONS : null));
		for (var field : MinecraftServer.class.getDeclaredFields()) {
			if (field.getType() == WorldGenSettings.class) {
				Bare.put(server, MinecraftServer.class, WorldGenSettings.class, new WorldGenSettings(OPTIONS, null));
			} else if (field.getType().getSimpleName().equals("ReloadableResources")) {
				Bare.put(server, MinecraftServer.class, field.getType(), Bare.make(field.getType()));
			}
		}
		level = Bare.make(ServerLevel.class);
		Bare.put(level, ServerLevel.class, MinecraftServer.class, server);
		// NeoForge asks the dimension for a seed of its own
		for (var field : ServerLevel.class.getDeclaredFields()) {
			if (field.getType() == OptionalLong.class) {
				Bare.put(level, ServerLevel.class, OptionalLong.class, OptionalLong.empty());
			}
		}
		Bare.put(level, Level.class, Holder.class, Holder.direct(Bare.make(DimensionType.class)));
	}

	private static SerializableChunkData parse(CompoundTag starts) {
		var structures = new CompoundTag();
		structures.put("starts", starts);
		var chunk = new CompoundTag();
		// Written in small letters since 26.4
		Stream.of("status", "Status").forEach(name -> chunk.putString(name, "minecraft:full"));
		chunk.put("structures", structures);
		return SerializableChunkData.parse(level, Bare.make(PalettedContainerFactory.class), chunk);
	}

	@SuppressWarnings("unchecked")
	private static Map<Structure, StructureStart> ready(SerializableChunkData chunk) throws ReflectiveOperationException {
		var field = SerializableChunkData.class.getDeclaredField("damascium$starts");
		field.setAccessible(true);
		return (Map<Structure, StructureStart>) field.get(chunk);
	}

	@Test
	void areWhatMinecraftWouldLoad() throws ReflectiveOperationException {
		var context = StructurePieceSerializationContext.fromLevel(level);
		var pos = new ChunkPos(3, 4);
		var tag = new StructureStart(structure, pos, 2,
				new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(new BlockPos(57, 90, 73)))))
				.createTag(context, pos);
		var starts = new CompoundTag();
		starts.put("minecraft:treasure", tag);
		starts.put("minecraft:gone", tag);
		var ready = ready(parse(starts));
		assertNotNull(ready, "nobody has loaded them");
		assertEquals(List.of(structure), List.copyOf(ready.keySet()));
		assertEquals(tag, ready.get(structure).createTag(context, pos));
	}

	@Test
	void mostChunksHaveNone() throws ReflectiveOperationException {
		assertNull(ready(parse(new CompoundTag())));
	}
}
