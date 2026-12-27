package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.LoaderSettings;
import net.neoforged.neoforge.client.config.NeoForgeClientConfig;
import org.junit.jupiter.api.BeforeAll;

/** The same once more for players who have turned off NeoForge's light. */
class MinecraftsLightTest extends MesherTest {
	@BeforeAll
	static void turnOff() {
		LoaderSettings.load();
		NeoForgeClientConfig.INSTANCE.enhancedLighting.set(false);
	}
}
