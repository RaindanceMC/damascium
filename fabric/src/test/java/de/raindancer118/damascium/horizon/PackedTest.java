package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PackedTest {
	private final Random random = new Random(9);

	/** @param values how many different ones there are, so 256 cannot be made any shorter */
	private byte[] bytes(int length, int values) {
		var bytes = new byte[length];
		for (int i = 0; i < length; i++) {
			bytes[i] = (byte) random.nextInt(values);
		}
		return bytes;
	}

	@Test
	void comesOutAsItWentIn() {
		for (int length : new int[] {0, 1, 63, 64, 5000, 300_000}) {
			for (int values : new int[] {1, 7, 256}) {
				var bytes = bytes(length, values);
				assertArrayEquals(bytes, Packed.open(Packed.pack(bytes), length));
			}
		}
	}

	@Test
	void isShorter() {
		assertTrue(Packed.pack(bytes(100_000, 7)).length < 50_000);
	}

	@Test
	void noticesDamage() {
		var packed = Packed.pack(bytes(5000, 7));
		assertThrows(IllegalArgumentException.class, () -> Packed.open(packed, 5001));
		assertThrows(IllegalArgumentException.class, () -> Packed.open(Arrays.copyOf(packed, packed.length / 2), 5000));
		assertThrows(IllegalArgumentException.class, () -> Packed.open(new byte[0], 5000));
		assertThrows(IllegalArgumentException.class, () -> Packed.open(bytes(100, 256), 5000));
	}
}
