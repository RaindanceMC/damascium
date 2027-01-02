package de.raindancer118.damascium.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Nobody without Damascium may see anything of it. */
class IntroductionsTest {
	private static final UUID PLAYER = new UUID(1, 2);

	private final Introductions introductions = new Introductions();

	@Test
	void playersWithoutModsNeverHearOfIt() {
		for (var brand : new String[] {null, "", "vanilla", "Geyser", "lunarclient:v2.20"}) {
			assertFalse(introductions.begin(PLAYER, brand));
			assertFalse(introductions.takeBack(PLAYER));
		}
	}

	@Test
	void whoeverHasModsButDoesNotAskForgetsIt() {
		for (var brand : new String[] {"fabric", "neoforge", "quilt", "fabric,norisk"}) {
			assertTrue(introductions.begin(PLAYER, brand));
			assertTrue(introductions.isOpen(PLAYER));
			assertTrue(introductions.takeBack(PLAYER));
			assertFalse(introductions.takeBack(PLAYER), "Once is enough");
		}
	}

	@Test
	void whoeverAsksKeepsIt() {
		introductions.begin(PLAYER, "fabric");
		introductions.asked(PLAYER);
		assertFalse(introductions.isOpen(PLAYER));
		assertFalse(introductions.takeBack(PLAYER));
		assertEquals(1, introductions.players());
		introductions.end(PLAYER);
		assertEquals(0, introductions.players());
	}
}
