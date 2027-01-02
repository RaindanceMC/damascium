package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Chunks as Paper writes them. */
class StarlightTest {
	private static final int VERSION = 11;
	private static ChunkBlocks.World world;

	@BeforeAll
	static void minecraft() {
		world = new ChunkBlocks.World(AllBiomes.load(false), 0, true, 0, 3);
	}

	private static CompoundTag section(int y, int skyState, byte[] sky) {
		var section = new CompoundTag();
		section.putByte("Y", (byte) y);
		if (skyState > 0) {
			section.putInt("starlight.skylight_state", skyState);
		}
		if (sky != null) {
			section.putByteArray(SerializableChunkData.SKY_LIGHT_TAG, sky);
		}
		return section;
	}

	private static byte[] bright() {
		var light = new byte[2048];
		java.util.Arrays.fill(light, (byte) 0x77);
		return light;
	}

	private static CompoundTag chunk(CompoundTag... sections) {
		var chunk = new CompoundTag();
		chunk.putString("status", "minecraft:full");
		chunk.putInt("xPos", 4);
		chunk.putInt("zPos", -2);
		chunk.putBoolean(SerializableChunkData.IS_LIGHT_ON_TAG, false);
		chunk.putInt("starlight.light_version", VERSION);
		var all = new ListTag();
		all.addAll(java.util.List.of(sections));
		chunk.put("sections", all);
		return chunk;
	}

	@Test
	void chunksOfPaperCount() {
		var chunk = chunk(section(0, 2, bright()));
		assertTrue(ChunkBlocks.of(chunk.copy(), world).isEmpty(), "Then none of this would be needed");
		var found = ChunkBlocks.of(Starlight.asMinecraft(chunk), world).orElseThrow();
		assertEquals(4, found.pos().x());
		assertEquals(7 << 4, found.light(3, 5, 9));
	}

	@Test
	void withoutLightTheyDoNot() {
		var chunk = chunk(section(0, 0, null));
		chunk.remove("starlight.light_version");
		assertTrue(ChunkBlocks.of(Starlight.asMinecraft(chunk), world).isEmpty());
		chunk.putInt("starlight.light_version", VERSION - 1);
		assertTrue(ChunkBlocks.of(Starlight.asMinecraft(chunk), world).isEmpty());
	}

	/** Dark and "as light as above" are not the same. */
	@Test
	void darkSectionsStayDark() {
		var found = ChunkBlocks.of(Starlight.asMinecraft(chunk(section(0, 1, null), section(1, 0, null), section(2, 2, bright()))), world)
				.orElseThrow();
		assertEquals(0, found.light(0, 5, 0));
		assertEquals(7 << 4, found.light(0, 20, 0));
	}

	@Test
	void hiddenLightIsNotUsed() {
		var chunk = Starlight.asMinecraft(chunk(section(0, 3, new byte[2048]), section(1, 2, bright())));
		assertFalse(chunk.getListOrEmpty("sections").getCompoundOrEmpty(0).contains(SerializableChunkData.SKY_LIGHT_TAG));
	}

	/** Worlds that came from elsewhere have chunks that Paper has not touched yet. */
	@Test
	void chunksOfMinecraftStayAsTheyAre() {
		var chunk = chunk(section(0, 0, bright()));
		chunk.remove("starlight.light_version");
		chunk.putBoolean(SerializableChunkData.IS_LIGHT_ON_TAG, true);
		var before = chunk.copy();
		assertEquals(before, Starlight.asMinecraft(chunk));
		assertArrayEquals(bright(), chunk.getListOrEmpty("sections").getCompoundOrEmpty(0).getByteArray("SkyLight").orElseThrow());
	}

	@Test
	void blocksAreThere() {
		var codec = PalettedContainerFactory.create(world.biomes()).blockStatesContainerCodec();
		var states = PalettedContainerFactory.create(world.biomes()).createForBlockStates();
		states.set(1, 2, 3, Blocks.STONE.defaultBlockState());
		var section = section(0, 2, bright());
		section.put("block_states", codec.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
		var found = ChunkBlocks.of(Starlight.asMinecraft(chunk(section)), world).orElseThrow();
		assertEquals(net.minecraft.world.level.block.Block.getId(Blocks.STONE.defaultBlockState()), found.state(1, 2, 3));
	}
}
