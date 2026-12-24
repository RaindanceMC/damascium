package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** docs/PROOF.md, lemma 19. */
class SectionCopiesTest {
	private final SectionCopies copies = new SectionCopies();

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static PalettedContainer<BlockState> section(Block block) {
		return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, block.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
	}

	private static List<BlockState> states() {
		var states = new ArrayList<BlockState>();
		Block.BLOCK_STATE_REGISTRY.forEach(states::add);
		return states;
	}

	@Test
	void theSameCopyServesAgain() {
		var section = section(Blocks.STONE);
		section.set(1, 2, 3, Blocks.DIRT.defaultBlockState());
		var first = copies.of(7, section);
		copies.nextFrame();
		assertSame(first, copies.of(7, section));
	}

	/** Every way Minecraft has to change a section, in any order. */
	@Test
	void aCopyIsNeverOlderThanTheSection() {
		var random = new Random(19);
		var states = states();
		var section = section(Blocks.STONE);
		for (int round = 0; round < 4000; round++) {
			int at = random.nextInt(4096);
			// Few kinds most of the time, so the list of them does not change with every block
			var state = states.get(random.nextInt(round % 1000 < 900 ? 12 : states.size()));
			switch (random.nextInt(round % 100 == 0 ? 5 : 4)) {
				case 0 -> section.set(at & 15, at >> 8, at >> 4 & 15, state);
				case 1 -> section.getAndSet(at & 15, at >> 8, at >> 4 & 15, state);
				case 2 -> section.getAndSetUnchecked(at & 15, at >> 8, at >> 4 & 15, state);
				case 4 -> section.read(sent(section(random.nextBoolean() ? Blocks.STONE : Blocks.SAND), state, at));
				default -> {
				}
			}
			var copy = copies.of(7, section);
			assertSame(state(section, at), copy.at(at));
			for (int i = random.nextInt(64); i < 4096; i += 64) {
				assertSame(state(section, i), copy.at(i), "block " + i + " in round " + round);
			}
		}
	}

	private static BlockState state(PalettedContainer<BlockState> section, int at) {
		return section.get(at & 15, at >> 8, at >> 4 & 15);
	}

	private static FriendlyByteBuf sent(PalettedContainer<BlockState> section, BlockState state, int at) {
		section.set(at & 15, at >> 8, at >> 4 & 15, state);
		var buffer = new FriendlyByteBuf(Unpooled.buffer());
		section.write(buffer);
		return buffer;
	}

	@Test
	void anotherSectionInTheSamePlaceIsAnother() {
		var first = copies.of(7, section(Blocks.STONE));
		var second = copies.of(7, section(Blocks.SAND));
		assertNotSame(first, second);
		assertSame(Blocks.SAND.defaultBlockState(), second.at(0));
	}

	@Test
	void whatHasToBeDrawnAgainIsCopiedAgain() {
		var section = section(Blocks.STONE);
		var first = copies.of(7, section);
		copies.changed(7);
		assertNotSame(first, copies.of(7, section));
	}

	/** Mods add block entities from other threads, although nobody should. */
	@Test
	void aMapThatChangesMeanwhileIsReadAgain() {
		int[] tries = {0};
		var restless = new HashMap<>(Map.of(1, 2)) {
			@Override
			public Set<Entry<Integer, Integer>> entrySet() {
				if (tries[0]++ < 3) {
					throw new ConcurrentModificationException();
				}
				return super.entrySet();
			}
		};
		assertEquals(Map.of(1, 2), SectionCopies.patiently(restless));
	}

	@Test
	void theOldestGoFirst() {
		var section = section(Blocks.STONE);
		var first = copies.of(0, section);
		var second = copies.of(1, section);
		for (int i = 2; i < SectionCopies.MOST; i++) {
			copies.of(i, section);
		}
		assertSame(first, copies.of(0, section));
		copies.of(SectionCopies.MOST, section);
		assertSame(first, copies.of(0, section));
		assertNotSame(second, copies.of(1, section));
	}
}
