package de.raindancer118.damascium.sharing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.world.level.chunk.DataLayer;
import org.junit.jupiter.api.Test;

class SharedLightTest {
	/** A layer next to the light that has to be in it. */
	private record Both(DataLayer layer, int[] expected) {
		Both copy() {
			return new Both(layer.copy(), expected.clone());
		}

		byte[] bytes() {
			var bytes = new byte[2048];
			for (int i = 0; i < 4096; i++) {
				bytes[i >> 1] |= (byte) (expected[i] << 4 * (i & 1));
			}
			return bytes;
		}

		void set(Random random) {
			int at = random.nextInt(4096);
			int light = random.nextInt(16);
			layer.set(at & 15, at >> 8, at >> 4 & 15, light);
			expected[at] = light;
		}

		void check() {
			for (int i = 0; i < 4096; i++) {
				assertEquals(expected[i], layer.get(i & 15, i >> 8, i >> 4 & 15));
			}
		}
	}

	/** Bytes somebody took along, and what they have to be from then on. */
	private record Taken(byte[] bytes, byte[] expected) {}

	@Test
	void everybodyKeepsTheirLight() {
		var random = new Random(32);
		for (int round = 0; round < 100; round++) {
			var all = new ArrayList<>(List.of(new Both(new DataLayer(), new int[4096])));
			var taken = new ArrayList<Taken>();
			for (int step = 0; step < 200; step++) {
				var one = all.get(random.nextInt(all.size()));
				switch (random.nextInt(10)) {
					case 0, 1 -> {
						if (all.size() < 10) {
							all.add(one.copy());
						}
					}
					case 2 -> taken.add(new Taken(SharedLight.read(one.layer), one.bytes()));
					case 3 -> {
						if (all.size() < 10) {
							all.add(new Both(SharedLight.createLayer(SharedLight.read(one.layer)), one.expected.clone()));
						}
					}
					case 6 -> {
						var other = all.get(random.nextInt(all.size()));
						boolean same = Arrays.equals(one.expected, other.expected);
						((SharedLight) one.layer).damascium$adoptIfEqual(SharedLight.read(other.layer));
						assertEquals(same || SharedLight.read(one.layer) == SharedLight.read(other.layer), same);
					}
					case 4 -> {
						int light = random.nextInt(4) == 0 ? 15 : random.nextInt(16);
						one.layer.fill(light);
						Arrays.fill(one.expected, light);
					}
					case 5 -> {
						// Another mod that writes past all methods
						int at = random.nextInt(2048);
						one.layer.getData()[at] = 0x31;
						one.expected[2 * at] = 1;
						one.expected[2 * at + 1] = 3;
					}
					default -> {
						for (int i = random.nextInt(30); i >= 0; i--) {
							one.set(random);
						}
					}
				}
			}
			all.forEach(Both::check);
			all.forEach(one -> assertArrayEquals(one.bytes(), one.layer.getData()));
			taken.forEach(one -> assertArrayEquals(one.expected, one.bytes));
		}
		for (int light = 0; light < 16; light++) {
			var expected = new byte[2048];
			Arrays.fill(expected, (byte) (light * 17));
			assertArrayEquals(expected, SharedLight.UNIFORM[light]);
		}
	}

	@Test
	void nothingIsCopiedUntilSomebodyWrites() {
		var layer = new DataLayer();
		layer.set(1, 2, 3, 4);
		var bytes = SharedLight.read(layer);
		assertSame(bytes, SharedLight.read(layer.copy()));
		var other = SharedLight.createLayer(bytes);
		assertSame(bytes, SharedLight.read(other));
		other.set(1, 2, 3, 5);
		assertNotSame(bytes, SharedLight.read(other));
		assertSame(bytes, SharedLight.read(layer));
	}

	@Test
	void whoJoinsStillWritesAlone() {
		var random = new Random(35);
		var layer = new Both(new DataLayer(), new int[4096]);
		for (int i = 0; i < 500; i++) {
			layer.set(random);
		}
		var noted = layer.bytes();
		((SharedLight) layer.layer).damascium$adoptIfEqual(noted);
		layer.layer.set(1, 2, 3, 15 - layer.expected[2 << 8 | 3 << 4 | 1]);
		assertArrayEquals(layer.bytes(), noted);
	}

	/** They count as homogenous then, which only makes a difference for light that has none. */
	@Test
	void fullLightNeedsNoBytes() {
		var bright = new byte[2048];
		Arrays.fill(bright, (byte) 255);
		var layer = SharedLight.createLayer(bright);
		assertEquals(true, layer.isDefinitelyHomogenous());
		assertEquals(false, layer.isEmpty());
		assertArrayEquals(bright, layer.getData());
		assertEquals(false, SharedLight.createLayer(new byte[2048]).isEmpty());
		assertEquals(false, SharedLight.createLayer(new byte[2048]).isDefinitelyHomogenous());
	}

	@Test
	void layersCanShare() {
		assertInstanceOf(SharedLight.class, new DataLayer());
	}
}
