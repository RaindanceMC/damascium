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
 * A byte per section, 4 x 4 x 4 of them side by side. The light engine reads and writes the 26 neighbors of every section that
 * comes or goes, which lie in one to eight of these cubes instead of 26 places all over a large table. Zero means "not there".
 */
public final class SectionBytes extends AbstractLong2ByteMap {
	private static final class Cube {
		private final long name;
		private final byte[] values = new byte[64];
		private int used;

		Cube(long name) {
			this.name = name;
		}
	}

	private final Long2ObjectOpenHashMap<Cube> cubes = new Long2ObjectOpenHashMap<>();
	private Cube last;
	private int size;

	private static long name(long section) {
		return SectionPos.asLong(SectionPos.x(section) >> 2, SectionPos.y(section) >> 2, SectionPos.z(section) >> 2);
	}

	private static int place(long section) {
		return SectionPos.x(section) & 3 | (SectionPos.y(section) & 3) << 2 | (SectionPos.z(section) & 3) << 4;
	}

	private Cube cube(long section) {
		long name = name(section);
		var cube = last;
		if (cube == null || cube.name != name) {
			last = cube = cubes.get(name);
		}
		return cube;
	}

	@Override
	public byte get(long section) {
		var cube = cube(section);
		return cube == null ? 0 : cube.values[place(section)];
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
		var cube = cube(section);
		if (cube == null) {
			last = cube = new Cube(name(section));
			cubes.put(cube.name, cube);
		}
		int place = place(section);
		byte before = cube.values[place];
		cube.values[place] = value;
		if (before == 0) {
			cube.used++;
			size++;
		}
		return before;
	}

	@Override
	public byte remove(long section) {
		var cube = cube(section);
		int place = place(section);
		if (cube == null || cube.values[place] == 0) {
			return 0;
		}
		byte before = cube.values[place];
		cube.values[place] = 0;
		size--;
		if (--cube.used == 0) {
			cubes.remove(cube.name);
			last = null;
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
		last = null;
		size = 0;
	}

	/** Nobody in Minecraft wants this. A copy is enough for whoever does. */
	@Override
	public ObjectSet<Long2ByteMap.Entry> long2ByteEntrySet() {
		var entries = new ObjectArrayList<Long2ByteMap.Entry>(size);
		cubes.long2ObjectEntrySet().fastForEach(entry -> {
			long name = entry.getLongKey();
			for (int i = 0; i < 64; i++) {
				if (entry.getValue().values[i] != 0) {
					long section = SectionPos.asLong(SectionPos.x(name) << 2 | i & 3, SectionPos.y(name) << 2 | i >> 2 & 3,
							SectionPos.z(name) << 2 | i >> 4);
					entries.add(new BasicEntry(section, entry.getValue().values[i]));
				}
			}
		});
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
