package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps translucent quads in order while the camera moves, far to near. The workers sort them: those of close sections after every block
 * the camera moved, the others when it enters another section.
 */
final class TranslucentSorter {
	private static final double CLOSE_BLOCKS = 32;

	/** Where the quads are. */
	interface Store {
		/** @return one number per translucent quad that has to follow it into another order, or null */
		int[] marks(Section section);

		/** @return the quads the way the graphics card wants them. For any thread */
		default int[] packed(int[] quads) {
			return quads;
		}

		/** @param quads as {@link #packed} returned them */
		void replace(Section section, int[] quads, int[] marks);
	}

	private record Sorted(Section section, int[] from, int[] quads, int[] marks) {}

	private final Store store;
	private final ReferenceLinkedOpenHashSet<Section> sections = new ReferenceLinkedOpenHashSet<>();
	private final ConcurrentLinkedQueue<Sorted> sorted = new ConcurrentLinkedQueue<>();
	private int running;
	private Vec3 sortedFor = Vec3.ZERO;
	/** Some quads came in an order for a camera that is elsewhere by now. */
	private boolean isLate;

	TranslucentSorter(Store store) {
		this.store = store;
	}

	void add(Section section) {
		sections.add(section);
	}

	void remove(Section section) {
		sections.remove(section);
	}

	/** @param from where the camera was when the quads of the mesh got their order */
	void built(Section section, Mesh mesh, Vec3 from, Vec3 camera) {
		section.sortedFor = from;
		isLate |= mesh.sortable != null && camera.distanceToSqr(from) >= 1;
	}

	/** Puts the quads that the workers are done with into their new order. */
	void takeSorted() {
		Sorted next;
		while ((next = sorted.poll()) != null) {
			running--;
			var section = next.section;
			if (section.isGone) {
				continue;
			}
			section.sorting = false;
			// A rebuild in the meantime brings its own order
			if (section.sortable == next.from) {
				store.replace(section, next.quads, next.marks);
			}
		}
	}

	void follow(Vec3 camera) {
		if (!isLate && camera.distanceToSqr(sortedFor) < 1) {
			return;
		}
		isLate = false;
		sortedFor = camera;
		for (var section : sections) {
			if (!isOutOfOrder(section, camera)) {
				continue;
			}
			if (section.sorting) {
				isLate = true;
			} else {
				sort(section, camera);
			}
		}
	}

	private static boolean isOutOfOrder(Section section, Vec3 camera) {
		var from = section.sortedFor;
		return camera.distanceToSqr(from) >= 1
				&& (section.box.distanceToSqr(camera) <= CLOSE_BLOCKS * CLOSE_BLOCKS || !isInSameSection(from, camera));
	}

	private static boolean isInSameSection(Vec3 one, Vec3 other) {
		return SectionPos.posToSectionCoord(one.x) == SectionPos.posToSectionCoord(other.x)
				&& SectionPos.posToSectionCoord(one.y) == SectionPos.posToSectionCoord(other.y)
				&& SectionPos.posToSectionCoord(one.z) == SectionPos.posToSectionCoord(other.z);
	}

	private void sort(Section section, Vec3 camera) {
		running++;
		section.sortedFor = camera;
		section.sorting = true;
		int[] from = section.sortable;
		int[] marks = store.marks(section);
		float x = (float) (camera.x - (section.x << 4));
		float y = (float) (camera.y - (section.y << 4));
		float z = (float) (camera.z - (section.z << 4));
		Workers.submit(mesher -> {
			int[] to = new int[from.length];
			var order = TranslucentOrder.sort(from, to, from.length / Quads.INTS, x, y, z);
			sorted.add(new Sorted(section, from, store.packed(to), TranslucentOrder.sort(marks, order)));
		});
	}

	int running() {
		return running;
	}
}
