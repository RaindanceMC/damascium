package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TranslucentSorterTest {
	private record Replaced(Section section, int[] quads, int[] marks) {}

	private final List<Replaced> replaced = new ArrayList<>();
	private final TranslucentSorter sorter = new TranslucentSorter(new TranslucentSorter.Store() {
		@Override
		public int[] marks(Section section) {
			return section.sortableMarks;
		}

		@Override
		public void replace(Section section, int[] quads, int[] marks) {
			replaced.add(new Replaced(section, quads, marks));
			section.sortable = quads;
		}
	});
	private final Section close = section(0, 4);
	private final Section far = section(10, 4);

	@BeforeAll
	static void start() throws ReflectiveOperationException {
		WorkersTest.start();
	}

	/** Quads one behind the other along x, each with its number as mark. */
	private static Section section(int x, int count) {
		var section = new Section(0, x, 0, 0);
		section.sortable = new int[count * Quads.INTS];
		section.sortableMarks = new int[count];
		for (int i = 0; i < count; i++) {
			section.sortableMarks[i] = i;
			for (int corner = 0; corner < 4; corner++) {
				int at = i * Quads.INTS + corner * Quads.CORNER_INTS;
				Quads.corner(section.sortable, at, 2 + 4 * i, corner / 2, corner % 2, -1, 0, 0, 0);
			}
		}
		return section;
	}

	@BeforeEach
	void add() {
		sorter.add(close);
		sorter.add(far);
	}

	private void moveTo(double x) throws InterruptedException {
		sorter.follow(new Vec3(x, 8, 8));
		for (int i = 0; sorter.running() > 0; i++) {
			assertTrue(i < 1_000, "nothing gets sorted");
			Thread.sleep(2);
			sorter.takeSorted();
		}
	}

	@Test
	void farQuadsComeFirst() throws InterruptedException {
		moveTo(0);
		assertEquals(1, replaced.stream().filter(one -> one.section == close).count());
		assertArrayEquals(new int[] {3, 2, 1, 0}, last(close));
		moveTo(15.5);
		assertArrayEquals(new int[] {0, 1, 2, 3}, last(close));
	}

	/** Marks do not follow the quads into the section, so each result is about the order before it. */
	private int[] last(Section section) {
		var marks = replaced.reversed().stream().filter(one -> one.section == section).findFirst().orElseThrow().marks;
		section.sortableMarks = marks;
		return marks;
	}

	@Test
	void onlyCloseOnesFollowEveryBlock() throws InterruptedException {
		moveTo(2);
		replaced.clear();
		moveTo(2.5);
		assertEquals(List.of(), replaced);
		moveTo(4);
		assertEquals(List.of(close), replaced.stream().map(Replaced::section).toList());
		replaced.clear();
		moveTo(17);
		// Two threads sort them, either may be the first
		assertEquals(Set.of(close, far), replaced.stream().map(Replaced::section).collect(Collectors.toSet()));
		assertEquals(2, replaced.size());
	}

	@Test
	void aRebuildBringsItsOwnOrder() throws InterruptedException {
		sorter.follow(new Vec3(4, 8, 8));
		close.sortable = close.sortable.clone();
		far.isGone = true;
		moveTo(4);
		assertEquals(List.of(), replaced);
	}

	/** It was built for a camera that has moved on since. */
	@Test
	void aLateMeshIsSortedAgain() throws InterruptedException {
		var camera = new Vec3(4, 8, 8);
		moveTo(camera.x);
		replaced.clear();
		var mesh = new Mesh();
		mesh.sortable = close.sortable;
		sorter.built(close, mesh, new Vec3(1, 8, 8), camera);
		moveTo(camera.x);
		assertEquals(List.of(close), replaced.stream().map(Replaced::section).toList());
	}
}
