package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import org.junit.jupiter.api.Test;

class ColumnsTest {
	@Test
	void namesExactlyTheMarkedSectionsFromBottomToTop() {
		var random = new Random(5);
		for (int count : new int[]{1, 16, 24, 63}) {
			int bottom = random.nextInt(20) - 10;
			var columns = new Columns(LevelHeightAccessor.create(bottom * 16, count * 16));
			var marked = new HashSet<Long>();
			for (int i = 0; i < 300; i++) {
				long section = SectionPos.asLong(random.nextInt(9) - 4, bottom + random.nextInt(count), random.nextInt(9) - 4);
				columns.mark(section);
				marked.add(section);
			}
			for (int x = -5; x <= 5; x++) {
				for (int z = -5; z <= 5; z++) {
					assertFalse(columns.visit(x, z, section -> { }), "not read yet");
					columns.read(ChunkPos.asLong(x, z));
					var expected = new ArrayList<Long>();
					for (int y = bottom; y < bottom + count; y++) {
						if (marked.contains(SectionPos.asLong(x, y, z))) {
							expected.add(SectionPos.asLong(x, y, z));
						}
					}
					var found = new ArrayList<Long>();
					assertTrue(columns.visit(x, z, found::add));
					assertEquals(expected, found);
				}
			}
		}
	}

	@Test
	void knowsNothingAboutVeryHighWorlds() {
		var columns = new Columns(LevelHeightAccessor.create(0, 64 * 16));
		columns.read(0);
		columns.mark(0);
		assertFalse(columns.visit(0, 0, section -> { }));
	}
}
