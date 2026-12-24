package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

class PoiColumnsTest {
	@Test
	void namesExactlyTheMarkedSectionsFromBottomToTop() {
		var random = new Random(5);
		for (int count : new int[] {1, 16, 24, 63}) {
			int bottom = random.nextInt(20) - 10;
			var columns = new PoiColumns(bottom, count);
			var marked = new HashSet<Long>();
			for (int i = 0; i < 300; i++) {
				long section = SectionPos.asLong(random.nextInt(9) - 4, bottom + random.nextInt(count), random.nextInt(9) - 4);
				columns.markSection(section);
				marked.add(section);
			}
			for (int x = -5; x <= 5; x++) {
				for (int z = -5; z <= 5; z++) {
					assertFalse(columns.visit(x, z, section -> {}), "not read yet");
					columns.markRead(x, z);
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
		var columns = new PoiColumns(0, 64);
		columns.markRead(0, 0);
		columns.markSection(0);
		assertFalse(columns.visit(0, 0, section -> {}));
	}
}
