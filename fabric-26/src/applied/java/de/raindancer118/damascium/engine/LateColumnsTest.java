package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.world.RainBiomes;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.server.Bootstrap;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Rain is only looked for once the view is known, once in each picture, and nothing holds the level after that. */
class LateColumnsTest {
	/** What nobody would write into the state. */
	private static final float UNTOUCHED = 5;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		if (!RenderSystem.isOnRenderThread()) {
			RenderSystem.initRenderThread();
		}
	}

	@AfterEach
	void end() {
		Engine.show(null);
	}

	@Test
	void looksOnceAndLetsTheLevelGo() throws ReflectiveOperationException {
		var engine = Bare.make(Engine.class);
		Bare.put(engine, Engine.class, "projection", new Matrix4f().setPerspective(1, 1, 0.05F, 1024));
		Engine.show(engine);
		// It does not rain there, which is what the state is told
		var level = Bare.make(ClientLevel.class);
		Bare.put(level, ClientLevel.class, "damascium$rainBiomes", new RainBiomes());
		var renderer = Bare.make(WeatherEffectRenderer.class);
		var state = new WeatherRenderState();

		state.intensity = UNTOUCHED;
		Given.extractRain(renderer, level, state);
		assertEquals(UNTOUCHED, state.intensity, "too early");
		assertSame(level, held(renderer));

		Given.prepareRain(renderer, state);
		assertEquals(0, state.intensity);
		assertNull(held(renderer));

		state.intensity = UNTOUCHED;
		Given.prepareRain(renderer, state);
		assertEquals(UNTOUCHED, state.intensity, "a second time");
	}

	private static Object held(WeatherEffectRenderer renderer) throws ReflectiveOperationException {
		var field = WeatherEffectRenderer.class.getDeclaredField("damascium$level");
		field.setAccessible(true);
		return field.get(renderer);
	}
}
