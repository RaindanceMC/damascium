package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RandomTickSectionsTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void knowsWhatEachSectionSays() {
		var random = new Random(26);
		int some = 0;
		for (int i = 0; i < 300; i++) {
			var sections = Chunks.random(random, i, 0, random.nextDouble()).getSections();
			var restless = new RandomTickSections(sections);
			for (int k = 0; k < sections.length; k++) {
				assertEquals(sections[k].isRandomlyTicking(), restless.ticksRandomly(k));
				some += restless.ticksRandomly(k) ? 1 : 0;
			}
		}
		assertTrue(some > 100 && some < 300 * 6, some + " of all");
	}

	/** Even while Minecraft is on its way through the sections. */
	@Test
	void hearsOfChanges() {
		var sections = Chunks.full(Blocks.STONE.defaultBlockState(), 0, 0).getSections();
		var restless = new RandomTickSections(sections);
		assertFalse(restless.ticksRandomly(0));
		sections[3].setBlockState(1, 2, 3, Blocks.GRASS_BLOCK.defaultBlockState());
		assertTrue(restless.ticksRandomly(3));
		sections[3].setBlockState(1, 2, 3, Blocks.DIRT.defaultBlockState());
		assertFalse(restless.ticksRandomly(3));
	}

	@Test
	void findsOutWhatNobodyTold() {
		var sections = Chunks.full(Blocks.STONE.defaultBlockState(), 0, 0).getSections();
		var restless = new RandomTickSections(sections);
		// From here on they tell somebody else
		new RandomTickSections(sections);
		assertFalse(restless.ticksRandomly(0));
		sections[3].setBlockState(1, 2, 3, Blocks.GRASS_BLOCK.defaultBlockState());
		int ticks = 0;
		while (!restless.ticksRandomly(3)) {
			restless.ticksRandomly(0);
			ticks++;
		}
		assertEquals(RandomTickSections.MAX_AGE_TICKS, ticks);
	}
}
