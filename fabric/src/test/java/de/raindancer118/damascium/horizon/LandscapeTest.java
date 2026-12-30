package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LandscapeTest {
	private static final int RADIUS = 8;

	@BeforeAll
	static void load() {
		AllBiomes.load(false);
	}

	private static ClientLevel level() throws ReflectiveOperationException {
		var chunks = Bare.make(ClientChunkCache.class);
		var constructor = ClientChunkCache.Storage.class.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		// Its middle is the chunk 0, 0
		Bare.put(chunks, ClientChunkCache.class, ClientChunkCache.Storage.class, constructor.newInstance(chunks, RADIUS));
		var level = Bare.make(ClientLevel.class);
		Bare.put(level, ClientLevel.class, ClientChunkCache.class, chunks);
		return level;
	}

	@Test
	void whatMinecraftKeepsAroundThePlayerIsLandscape() throws ReflectiveOperationException {
		var level = level();
		assertTrue(GameAround.isLandscape(level, 0, 0));
		assertTrue(GameAround.isLandscape(level, -RADIUS, RADIUS));
		assertFalse(GameAround.isLandscape(level, RADIUS + 1, 0));
	}

	@Test
	void theBlocksOfShipsAreNot() throws ReflectiveOperationException {
		assertFalse(GameAround.isLandscape(level(), 1_280_000, 1_280_000));
	}
}
