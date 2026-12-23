package de.raindancer118.damascium.sharing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.SharedConstants;
import net.minecraft.core.IdMapper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SharedTest {
	private static final int SIZE = 4096;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static PalettedContainer<BlockState> fresh() {
		return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
	}

	/** A container next to what has to be in it. */
	private record Both(PalettedContainer<BlockState> container, BlockState[] expected) {
		static Both start() {
			var expected = new BlockState[SIZE];
			Arrays.fill(expected, Blocks.AIR.defaultBlockState());
			return new Both(fresh(), expected);
		}

		Both copy() {
			return new Both(container.copy(), expected.clone());
		}

		void write(Random random, int kinds, int times) {
			for (int i = 0; i < times; i++) {
				int at = random.nextInt(SIZE);
				var state = Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(kinds));
				if (random.nextBoolean()) {
					assertSame(expected[at], container.getAndSet(at & 15, at >> 8, at >> 4 & 15, state));
				} else {
					container.set(at & 15, at >> 8, at >> 4 & 15, state);
				}
				expected[at] = state;
			}
		}

		/** As if it came from a server. */
		void read(Both other) {
			var bytes = new FriendlyByteBuf(Unpooled.buffer());
			other.container.write(bytes);
			assertEquals(bytes.readableBytes(), other.container.getSerializedSize());
			container.read(bytes);
			System.arraycopy(other.expected, 0, expected, 0, SIZE);
		}

		void check() {
			for (int i = 0; i < SIZE; i++) {
				assertSame(expected[i], container.get(i & 15, i >> 8, i >> 4 & 15));
			}
		}
	}

	@Test
	void copiesOfCopiesStayWhatTheyAre() {
		var random = new Random(29);
		for (int round = 0; round < 60; round++) {
			int kinds = new int[] {2, 14, 60, 200, 20_000}[round % 5];
			var all = new ArrayList<>(List.of(Both.start()));
			for (int step = 0; step < 120; step++) {
				var one = all.get(random.nextInt(all.size()));
				switch (random.nextInt(8)) {
					case 0, 1 -> {
						if (all.size() < 12) {
							all.add(one.copy());
						}
					}
					case 2 -> one.read(all.get(random.nextInt(all.size())));
					case 3 -> {
						if (all.size() > 1) {
							all.remove(all.indexOf(one));
						}
					}
					default -> one.write(random, kinds, 1 + random.nextInt(40));
				}
			}
			all.forEach(Both::check);
		}
	}

	@Test
	void nothingIsCopiedUntilSomebodyWrites() {
		var one = Both.start();
		one.write(new Random(1), 100, 500);
		var data = one.container.data;
		var copy = one.copy();
		assertSame(data, copy.container.data);
		assertSame(data, one.container.data);
		copy.write(new Random(2), 100, 1);
		assertNotSame(data, copy.container.data);
		assertSame(data, one.container.data);
		var own = copy.container.data;
		copy.write(new Random(3), 10, 5);
		assertSame(own, copy.container.data);
	}

	/** Minecraft's copy asks the container it was made from for more room, and changes that one. */
	@Test
	void aCopyThatNeedsMoreRoomLeavesTheOtherAlone() {
		var one = Both.start();
		one.write(new Random(4), 14, 300);
		var copy = one.copy();
		copy.write(new Random(5), 5_000, 3_000);
		one.check();
		copy.check();
	}

	@Test
	void sameNumbersAreNotEnough() {
		for (int kinds : new int[] {3, 40}) {
			var one = fresh();
			var other = fresh();
			for (int i = 0; i < SIZE; i++) {
				one.set(i & 15, i >> 8, i >> 4 & 15, Block.BLOCK_STATE_REGISTRY.byId(i % kinds));
				other.set(i & 15, i >> 8, i >> 4 & 15, Block.BLOCK_STATE_REGISTRY.byId(i % kinds == 0 ? 0 : 100 + i % kinds));
			}
			assertArrayEquals(one.data.storage().getRaw(), other.data.storage().getRaw());
			assertFalse(Once.isSame(one.data, other.data));
			assertTrue(Once.isSame(one.data, one.copy().data));
		}
	}

	@Test
	void sectionsOfOneKindAreAlike() {
		var air = fresh();
		var other = fresh();
		assertSame(air.data, other.data);
		var stone = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.STONE.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
		var read = fresh();
		var bytes = new FriendlyByteBuf(Unpooled.buffer());
		stone.write(bytes);
		read.read(bytes);
		assertSame(stone.data, read.data);
		assertSame(air.data, other.data);
		var saved = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());
		var loaded = saved.parse(NbtOps.INSTANCE, saved.encodeStart(NbtOps.INSTANCE, stone).getOrThrow()).getOrThrow();
		assertSame(stone.data, loaded.data);

		stone.set(1, 2, 3, Blocks.DIRT.defaultBlockState());
		assertSame(Blocks.DIRT.defaultBlockState(), stone.get(1, 2, 3));
		assertSame(Blocks.STONE.defaultBlockState(), stone.get(1, 2, 4));
		assertSame(Blocks.STONE.defaultBlockState(), read.get(1, 2, 3));
		assertSame(Blocks.STONE.defaultBlockState(), loaded.getAndSet(1, 2, 3, Blocks.STONE.defaultBlockState()));
	}

	/** The same thing with another number, and in a container with fewer places. */
	@Test
	void onlyWhatAnswersTheSameIsAlike() {
		var stone = Blocks.STONE.defaultBlockState();
		var ids = new IdMapper<BlockState>();
		ids.add(Blocks.DIRT.defaultBlockState());
		for (int i = 0; i < 300; i++) {
			ids.addMapping(stone, i + 1);
		}
		var states = PalettedContainer.Strategy.SECTION_STATES;
		var usual = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, stone, states);
		for (var different : List.of(new PalettedContainer<>(ids, stone, states), new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, stone, PalettedContainer.Strategy.SECTION_BIOMES))) {
			assertNotSame(usual.data, different.data);
			assertSame(stone, different.get(1, 2, 3));
		}
		var bytes = new FriendlyByteBuf(Unpooled.buffer());
		new PalettedContainer<>(ids, stone, states).write(bytes);
		bytes.skipBytes(1);
		assertEquals(300, bytes.readVarInt());
	}

	/** Like server and client: what one has written arrives at the other, and then they have it together until one of them goes on. */
	@Test
	void whoeverHasTheSameJoins() {
		var random = new Random(33);
		int joined = 0;
		for (int round = 0; round < 300; round++) {
			var server = Both.start();
			server.write(random, new int[] {2, 14, 60, 200, 20_000}[round % 5], random.nextInt(600));
			var client = Both.start();
			client.read(server);
			if (random.nextInt(4) == 0) {
				server.write(random, 5, 1);
			}
			boolean same = Arrays.equals(server.expected, client.expected);
			Once.join(server.container, Shared.class.cast(client.container).damascium$share());
			if (server.container.data == client.container.data) {
				joined++;
				assertTrue(same);
			}
			server.check();
			for (int step = 0; step < 4; step++) {
				(random.nextBoolean() ? server : client).write(random, 300, random.nextInt(3));
			}
			server.check();
			client.check();
		}
		assertTrue(joined > 200, "joined " + joined);
	}

	/** One thread writes what only grows, the other copies: each copy has to stand still. */
	@Test
	void copiesFromOtherThreadsStandStill() throws InterruptedException {
		var container = fresh();
		var ends = new AtomicBoolean();
		var writer = new Thread(() -> {
			var random = new Random(6);
			while (!ends.get()) {
				int at = random.nextInt(SIZE);
				container.set(at & 15, at >> 8, at >> 4 & 15, Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(40)));
			}
		});
		writer.start();
		try {
			for (int i = 0; i < 3_000; i++) {
				var copy = container.copy();
				var before = copy.data;
				// The write under way may still arrive
				Thread.onSpinWait();
				Thread.yield();
				var first = before.storage().getRaw().clone();
				Thread.yield();
				int moved = 0;
				var second = before.storage().getRaw();
				for (int word = 0; word < first.length; word++) {
					moved += first[word] == second[word] ? 0 : 1;
				}
				assertTrue(moved <= 1, "a copy moved in " + moved + " places");
				assertSame(before, copy.data);
			}
		} finally {
			ends.set(true);
			writer.join();
		}
	}

	@Test
	void containersCanShare() {
		assertInstanceOf(Shared.class, fresh());
	}
}
