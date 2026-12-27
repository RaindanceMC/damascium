package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.vulkan.Software;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What happens if there is more terrain than the graphics card takes. */
class FullCardTest {
	private static Place place;
	private static MeshStyle style;

	@BeforeAll
	static void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Software.open();
		style = new MeshStyle(Looks.load(true), true, 2, null);
		var random = new Random(3);
		place = new Place(random, Place.landscape(random), 0.3, Place.biomes(random));
	}

	private static void fill(int distance) {
		var engine = new Engine(place.level, (section, read) -> {}, distance, style);
		engine.giveUp();
		engine.giveUp();
		engine.close();
	}

	/** Only a world that is small already goes back to Minecraft. */
	@Test
	void theWorldGetsSmallerFirst() {
		assertFalse(Engine.isMissing());
		assertFalse(Engine.isOutOfRoom());
		assertEquals(Distance.MOST, Engine.farthest());
		fill(40);
		assertFalse(Engine.isMissing());
		int fewer = Engine.farthest();
		assertTrue(fewer >= VideoMemory.ENOUGH && fewer < 40, () -> fewer + " chunks");
		assertEquals(fewer, Engine.farthestInWorld());
		Engine.nextWorld();
		assertEquals(Distance.MOST, Engine.farthest());
		fill(VideoMemory.ENOUGH);
		assertTrue(Engine.isMissing());
		assertTrue(Engine.isOutOfRoom());
		assertTrue(Engine.isMissing(true), "a shader pack does not make room");
		assertFalse(Engine.canDrawForPacks());
		assertEquals(Distance.MINECRAFTS_MOST, Engine.farthest());
	}
}
