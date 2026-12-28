package de.raindancer118.damascium.engine;

import java.util.Arrays;
import java.util.function.IntFunction;
import net.minecraft.world.phys.Vec3;

/** The sections among the listed ones that can throw a shadow, however the camera turns. */
final class ShadowCasters {
	/** In the highest bit of an id: all sides of the section are needed. The same is in cull.csh. */
	private static final int WHOLE = 1 << 31;

	/** Of the sections found, see {@link #id}. */
	int[] entries = {};
	private int[] listed;
	private ShadowSearch.Found lit;
	private int x;
	private int y;
	private int z;
	private int sections;

	/**
	 * @param listed ids of sections, never changed afterwards
	 * @param at the section with an id, null if it is gone
	 * @param sections how many there may be along each axis between the camera's and one that throws a shadow
	 * @param lit never changed afterwards. Null if all of them count
	 * @return whether {@link #entries} is new
	 */
	boolean update(int[] listed, IntFunction<Section> at, Vec3 camera, int sections, ShadowSearch.Found lit) {
		int x = (int) Math.floor(camera.x / 16);
		int y = (int) Math.floor(camera.y / 16);
		int z = (int) Math.floor(camera.z / 16);
		if (listed == this.listed && lit == this.lit && x == this.x && y == this.y && z == this.z && sections == this.sections) {
			return false;
		}
		this.listed = listed;
		this.lit = lit;
		this.x = x;
		this.y = y;
		this.z = z;
		this.sections = sections;
		int[] found = new int[listed.length];
		int count = 0;
		for (int id : listed) {
			var section = at.apply(id);
			if (section != null && isClose(section) && (lit == null || lit.has(section.slot))) {
				found[count++] = lit == null || lit.isWhole(section.slot) ? id | WHOLE : id;
			}
		}
		entries = Arrays.copyOf(found, count);
		return true;
	}

	static int id(int entry) {
		return entry & ~WHOLE;
	}

	static boolean isWhole(int entry) {
		return entry < 0;
	}

	private boolean isClose(Section section) {
		return Math.abs(section.x - x) <= sections && Math.abs(section.y - y) <= sections && Math.abs(section.z - z) <= sections;
	}
}
