package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.Codec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LazyTagTest {
	private static Codec<PalettedContainer<BlockState>> codec;

	@BeforeAll
	static void minecraft() {
		Chunks.HEIGHT.getHeight();
		codec = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES,
				Blocks.AIR.defaultBlockState());
	}

	private static void change(PalettedContainer<BlockState> container, Random random, int times) {
		for (int i = 0; i < times; i++) {
			container.getAndSetUnchecked(random.nextInt(16), random.nextInt(16), random.nextInt(16),
					Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(Block.BLOCK_STATE_REGISTRY.size())));
		}
	}

	private static Tag now(PalettedContainer<BlockState> container) {
		return codec.encodeStart(NbtOps.INSTANCE, container).getOrThrow();
	}

	private static byte[] bytes(Tag tag) throws IOException {
		var bytes = new ByteArrayOutputStream();
		var root = new CompoundTag();
		root.put("block_states", tag);
		NbtIo.write(root, new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	@Test
	void savesWhatWasThereAtThatMoment() throws IOException {
		var random = new Random(15);
		for (int round = 0; round < 300; round++) {
			var container = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(),
					PalettedContainer.Strategy.SECTION_STATES);
			change(container, random, new int[] {0, 1, 30, 400}[round % 4]);
			var expected = now(container);
			var late = LazyTag.pack(container, LazyTagTest::now);
			change(container, random, 1 + random.nextInt(50));
			switch (round % 5) {
				case 0 -> assertEquals(expected, late);
				case 1 -> assertEquals(late, expected);
				case 2 -> assertEquals(expected, late.copy());
				case 3 -> assertEquals(expected.toString(), late.toString());
				default -> assertEquals(expected.hashCode(), late.hashCode());
			}
			assertArrayEquals(bytes(expected), bytes(late));
			// Somebody who wants to add something may
			late.put("mine", StringTag.valueOf("too"));
			((CompoundTag) expected).put("mine", StringTag.valueOf("too"));
			assertEquals(expected, late);
		}
	}

	@Test
	void packsOnceAndOnlyIfSomebodyLooks() throws Exception {
		var container = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(),
				PalettedContainer.Strategy.SECTION_STATES);
		change(container, new Random(16), 300);
		var expected = now(container);
		var times = new AtomicInteger();
		var late = LazyTag.pack(container, copy -> {
			times.incrementAndGet();
			return now(copy);
		});
		var section = new CompoundTag();
		section.put("block_states", late);
		assertFalse(section.isEmpty());
		assertEquals(0, times.get());
		var barrier = new CyclicBarrier(8);
		try (var threads = Executors.newFixedThreadPool(8)) {
			for (var answer : threads.invokeAll(IntStream.range(0, 8).mapToObj(i -> (Callable<Boolean>) () -> {
				barrier.await();
				return expected.equals(late);
			}).toList())) {
				assertEquals(true, answer.get());
			}
		}
		assertEquals(1, times.get());
	}

	@Test
	void failsWhereItIsLookedAt() {
		var container = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(),
				PalettedContainer.Strategy.SECTION_STATES);
		var late = LazyTag.pack(container, copy -> {
			throw new IllegalStateException("cannot be saved");
		});
		assertThrows(IllegalStateException.class, () -> bytes(late));
		assertThrows(IllegalStateException.class, () -> bytes(late));
	}
}
