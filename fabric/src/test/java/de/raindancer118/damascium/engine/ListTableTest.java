package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ListTableTest {
	private final ListTable table = new ListTable(8);

	@Test
	void startsEveryListWithZeros() {
		begin(8, 1);
		table.changes();
		begin(8, 2);
		table.changes();

		var numbers = table.begin(16);

		for (int at = 0; at < 16; at++) {
			assertEquals(0, numbers.get(at));
		}
	}

	@Test
	void givesWhatIsNew() {
		begin(8, 7);

		var changes = table.changes();

		assertNotNull(changes);
		assertEquals(8, changes.remaining());
		assertEquals(7, changes.getInt(0));
	}

	@Test
	void doesNotGoBackToTheListBefore() {
		begin(8, 1);
		table.changes();
		begin(8, 2);
		table.changes();

		assertNull(table.changes(), "the same list drawn a second time");
	}

	@Test
	void leavesOutWhatIsAlreadyThere() {
		begin(8, 1);
		table.changes();
		begin(8, 1);

		assertNull(table.changes());
	}

	@Test
	void comparesWithWhatWasGivenLast() {
		begin(8, 1);
		table.changes();
		begin(8, 2);
		table.changes();
		begin(8, 1);

		assertEquals(1, table.changes().getInt(0));
	}

	@Test
	void growsWithTheList() {
		begin(64, 3);

		assertEquals(64, table.changes().remaining());
		begin(8, 3);
		assertEquals(8, table.changes().remaining());
	}

	private void begin(int bytes, int first) {
		table.begin(bytes).putInt(0, first);
	}
}
