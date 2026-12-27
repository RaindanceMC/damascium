package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.raindancer118.damascium.engine.Engine;
import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.Bootstrap;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Minecraft asks for the terrain on its own, without the frame of the pack around it. */
class BrokenTerrainTest {
	/** There is nothing that it could draw with. */
	private final Engine engine = Reach.make(Engine.class);

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void search() throws ReflectiveOperationException {
		var reach = Reach.field(Engine.class.getSuperclass(), "reach");
		reach.set(engine, Reach.make(reach.getType()));
	}

	@AfterEach
	void forget() throws IllegalAccessException {
		Reach.field(Shading.class, "problem").set(null, null);
	}

	private void draw() {
		engine.draw(RenderType.solid(), new Matrix4f(), new Matrix4f(), 0, 0, 0);
	}

	@Test
	void endsThePackAndNotTheGame() throws IllegalAccessException {
		var passes = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {TerrainPasses.class},
				(self, method, values) -> method.getReturnType() == boolean.class ? false : null);
		Reach.field(Engine.class, "passes").set(engine, passes);
		try (var pack = new FakePack()) {
			// In the end Minecraft gets its picture back, and there is none
			assertThrows(NullPointerException.class, this::draw);
			assertFalse(Frame.isDrawing());
			assertNotNull(Shading.problem());
			assertDoesNotThrow(this::draw, "the next layer");
		}
	}

	@Test
	void isAnErrorWithoutAPack() {
		assertThrows(NullPointerException.class, this::draw);
		assertNull(Shading.problem());
	}
}
