package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BufferedOutputTest {
	@Test
	void passesOnEverythingInOrder() throws IOException {
		var random = new Random(15);
		for (int round = 0; round < 300; round++) {
			var expected = new ByteArrayOutputStream();
			var closed = new boolean[1];
			var found = new ByteArrayOutputStream() {
				@Override
				public void close() {
					closed[0] = true;
				}
			};
			try (var gathered = new BufferedOutput(found)) {
				for (int i = 0; i < 400; i++) {
					var piece = new byte[random.nextInt(random.nextInt(20) == 0 ? 20_000 : 60)];
					random.nextBytes(piece);
					int from = random.nextInt(piece.length + 1);
					gathered.write(piece, from, piece.length - from);
					expected.write(piece, from, piece.length - from);
					gathered.write(i);
					expected.write(i);
					if (random.nextInt(50) == 0) {
						gathered.flush();
						assertArrayEquals(expected.toByteArray(), found.toByteArray());
					}
				}
			}
			assertTrue(closed[0]);
			assertArrayEquals(expected.toByteArray(), found.toByteArray());
		}
	}
}
