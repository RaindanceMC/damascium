package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.raindancer118.damascium.Bare;
import net.minecraft.client.renderer.debug.OctreeDebugRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** With the engine Minecraft has no tree of sections to show. */
class OctreeTest {
	@AfterEach
	void leave() throws ReflectiveOperationException {
		enter(null);
	}

	private static void enter(Engine engine) throws ReflectiveOperationException {
		var current = Engine.class.getDeclaredField("current");
		current.setAccessible(true);
		current.set(null, engine);
	}

	private static void show() {
		new OctreeDebugRenderer(null).emitGizmos(0, 0, 0, null, null, 0);
	}

	@Test
	void debugScreenDoesNotCrash() throws ReflectiveOperationException {
		assertThrows(NullPointerException.class, OctreeTest::show, "without the engine Minecraft goes on to ask its own sections");
		enter(Bare.make(Engine.class));
		assertDoesNotThrow(OctreeTest::show);
	}
}
