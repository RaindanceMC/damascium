package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PreparedTagTest {
	@BeforeAll
	static void minecraft() {
		Chunks.HEIGHT.getHeight();
	}

	private static CompoundTag chunk(Random random) {
		var sections = new ListTag();
		for (var section : Chunks.random(random, 0, 0, random.nextDouble()).getSections()) {
			var tag = new CompoundTag();
			if (random.nextInt(5) > 0) {
				var packed = (CompoundTag) ChunkSerializer.BLOCK_STATE_CODEC.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow();
				if (random.nextInt(6) == 0) {
					packed.getList("palette", 10).getCompound(0).putString("Name", "nobody:knows_this");
				}
				tag.put("block_states", packed);
			}
			sections.add(tag);
		}
		var chunk = new CompoundTag();
		chunk.put("sections", sections);
		return chunk;
	}

	/** Blocks, where Minecraft would complain, and what it would say. */
	private static String describe(DataResult<?> result) {
		var text = new StringBuilder();
		var container = result.promotePartial(error -> text.append(error).append('\n')).result();
		if (container.isPresent()) {
			@SuppressWarnings("unchecked")
			var blocks = (PalettedContainer<BlockState>) container.get();
			for (int i = 0; i < 4096; i++) {
				text.append(Block.BLOCK_STATE_REGISTRY.getId(blocks.get(i & 15, i >> 8, i >> 4 & 15))).append(' ');
			}
		}
		return text.toString();
	}

	@Test
	void findsTheSameBlocksAndErrors() {
		var random = new Random(19);
		int errors = 0;
		for (int round = 0; round < 80; round++) {
			var chunk = chunk(random);
			var before = chunk.copy();
			PreparedTag.prepareSections(chunk, ChunkSerializer.BLOCK_STATE_CODEC, Codec.EMPTY.codec());
			assertEquals(before, chunk);
			assertEquals(before.toString(), chunk.toString());
			var sections = chunk.getList("sections", 10);
			for (int i = 0; i < sections.size(); i++) {
				var section = sections.getCompound(i);
				if (!section.contains("block_states")) {
					continue;
				}
				var tag = section.getCompound("block_states");
				var expected = describe(ChunkSerializer.BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE,
						before.getList("sections", 10).getCompound(i).getCompound("block_states")));
				var prepared = PreparedTag.take(tag);
				assertNotNull(prepared);
				assertEquals(expected, describe((DataResult<?>) prepared.orElseThrow()));
				assertNull(PreparedTag.take(tag), "everybody gets one of their own");
				assertEquals(expected, describe(ChunkSerializer.BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE, tag)));
				errors += expected.contains("nobody:knows_this") ? 1 : 0;
			}
		}
		assertTrue(errors > 20, errors + " with a block that is gone");
	}

	@Test
	void whoeverChangesTheTagGetsWhatIsInItNow() {
		var section = new CompoundTag();
		var container = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(),
				PalettedContainer.Strategy.SECTION_STATES);
		section.put("block_states", ChunkSerializer.BLOCK_STATE_CODEC.encodeStart(NbtOps.INSTANCE, container).getOrThrow());
		var sections = new ListTag();
		sections.add(section);
		for (int way = 0; way < 2; way++) {
			var chunk = new CompoundTag();
			chunk.put("sections", sections.copy());
			PreparedTag.prepareSections(chunk, ChunkSerializer.BLOCK_STATE_CODEC, Codec.EMPTY.codec());
			var tag = chunk.getList("sections", 10).getCompound(0).getCompound("block_states");
			if (way == 0) {
				tag.put("mine", StringTag.valueOf("too"));
			} else {
				tag.remove("palette");
			}
			assertNull(PreparedTag.take(tag));
		}
		assertNull(PreparedTag.take(section.getCompound("block_states")));
		assertNull(PreparedTag.take(StringTag.valueOf("no compound")));
	}

	@Test
	void loadsEachStructureOnce() {
		var starts = new CompoundTag();
		for (var name : List.of("village", "gone", "broken", "nothing")) {
			var start = new CompoundTag();
			start.putString("id", name);
			starts.put(name, start);
		}
		starts.putString("text", "is no start");
		var structures = new CompoundTag();
		structures.put("starts", starts);
		var chunk = new CompoundTag();
		chunk.put("structures", structures);
		var before = chunk.copy();
		var loaded = new ArrayList<String>();
		PreparedTag.prepareStructures(chunk, name -> !name.equals("gone"), start -> {
			loaded.add(start.getString("id"));
			return switch (start.getString("id")) {
				case "broken" -> throw new IllegalStateException();
				case "nothing" -> null;
				default -> new int[] {118};
			};
		});
		assertEquals(before, chunk);
		assertEquals(Set.of("village", "broken", "nothing"), Set.copyOf(loaded));
		assertEquals(3, loaded.size());
		var now = chunk.getCompound("structures").getCompound("starts");
		assertEquals(118, ((int[]) PreparedTag.take(now.getCompound("village")).orElseThrow())[0]);
		assertNull(PreparedTag.take(now.getCompound("village")));
		assertNull(PreparedTag.take(now.getCompound("gone")));
		assertNull(PreparedTag.take(now.getCompound("broken")));
		assertEquals(Optional.empty(), PreparedTag.take(now.getCompound("nothing")));
	}

	@Test
	void aChunkWithoutStructuresStaysAsItIs() {
		var chunk = new CompoundTag();
		PreparedTag.prepareStructures(chunk, name -> true, start -> start);
		assertEquals(new CompoundTag(), chunk);
	}
}
