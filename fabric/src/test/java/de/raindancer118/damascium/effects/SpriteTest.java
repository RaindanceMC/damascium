package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SpriteTest {
	/** The upper end of a streak points where it moves, see swarm.vsh. */
	@Test
	void streaksFlyWithTheirBrightEndFirst() throws IOException {
		try (var file = Objects.requireNonNull(Sprite.class.getResourceAsStream("/assets/damascium/effects/sprites.png"))) {
			var image = ImageIO.read(file);
			int x = at(Sprite.STREAK, image.getWidth());
			int top = at(Sprite.STREAK >>> 16, image.getHeight());
			int bottom = at(Sprite.STREAK >>> 48, image.getHeight());
			for (int y = top + 1; y < bottom; y++) {
				assertTrue(image.getRGB(x, y) >>> 24 < image.getRGB(x, y - 1) >>> 24, "gets fainter to its end, but not at " + y);
			}
		}
	}

	private static int at(long edge, int size) {
		return Math.round((edge & 0xFFFF) / 65535F * size);
	}
}
