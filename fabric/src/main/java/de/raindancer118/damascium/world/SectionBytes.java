package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.AbstractLong2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.AbstractObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.SectionPos;

/**
 * A byte for each section of a world, stored in cubes of 4 x 4 x 4 sections. The light engine reads and writes the 26 neighbors of every
 * section that comes or goes. These lie in one to eight cubes here, instead of 26 places all over a large hash table. Zero means "not
 * there". Lemma "light" of docs/proof/world.md.
 */
public final class SectionBytes extends AbstractLong2ByteMap {
	private static final int SECTIONS_PER_CUBE = 4 * 4 * 4;

	/** The values of 4 x 4 x 4 sections. */
	private static final class Cube {
		private final long key;
		private final byte[] values = new byte[SECTIONS_PER_CUBE];
		/** How many of the values are not zero. */
		private int count;

		Cube(long key) {
			this.key = key;
		}
	}

	private final Long2ObjectOpenHashMap<Cube> cubes = new Long2ObjectOpenHashMap<>();
	/** The one that was asked for last, null if it does not exist. */
	private Cube lastCube;
	private int size;

	private static long cubeKey(long section) {
		return SectionPos.asLong(SectionPos.x(section) >> 2, SectionPos.y(section) >> 2, SectionPos.z(section) >> 2);
	}

	private static int slot(long section) {
		return SectionPos.x(section) & 3 | (SectionPos.y(section) & 3) << 2 | (SectionPos.z(section) & 3) << 4;
	}

	private Cube cubeOf(long section) {
		long key = cubeKey(section);
		var cube = lastCube;
		if (cube == null || cube.key != key) {
			cube = cubes.get(key);
			lastCube = cube;
		}
		return cube;
	}

	@Override
	public byte get(long section) {
		var cube = cubeOf(section);
		return cube == null ? 0 : cube.values[slot(section)];
	}

	@Override
	public boolean containsKey(long section) {
		return get(section) != 0;
	}

	@Override
	public byte put(long section, byte value) {
		if (value == 0) {
			return remove(section);
		}
		var cube = cubeOf(section);
		if (cube == null) {
			cube = new Cube(cubeKey(section));
			cubes.put(cube.key, cube);
			lastCube = cube;
		}
		int slot = slot(section);
		byte before = cube.values[slot];
		cube.values[slot] = value;
		if (before == 0) {
			cube.count++;
			size++;
		}
		return before;
	}

	@Override
	public byte remove(long section) {
		var cube = cubeOf(section);
		int slot = slot(section);
		if (cube == null || cube.values[slot] == 0) {
			return 0;
		}
		byte before = cube.values[slot];
		cube.values[slot] = 0;
		size--;
		if (--cube.count == 0) {
			cubes.remove(cube.key);
			lastCube = null;
		}
		return before;
	}

	@Override
	public int size() {
		return size;
	}

	@Override
	public void clear() {
		cubes.clear();
		lastCube = null;
		size = 0;
	}

	/** @return a copy of the entries. Nothing in Minecraft asks for them, so it does not have to be fast */
	@Override
	public ObjectSet<Long2ByteMap.Entry> long2ByteEntrySet() {
		var entries = new ObjectArrayList<Long2ByteMap.Entry>(size);
		for (var cube : cubes.values()) {
			for (int slot = 0; slot < SECTIONS_PER_CUBE; slot++) {
				if (cube.values[slot] != 0) {
					long section = SectionPos.asLong(SectionPos.x(cube.key) << 2 | slot & 3, SectionPos.y(cube.key) << 2 | slot >> 2 & 3,
							SectionPos.z(cube.key) << 2 | slot >> 4);
					entries.add(new BasicEntry(section, cube.values[slot]));
				}
			}
		}
		return new AbstractObjectSet<>() {
			@Override
			public ObjectIterator<Long2ByteMap.Entry> iterator() {
				return entries.iterator();
			}

			@Override
			public int size() {
				return entries.size();
			}
		};
	}
}
