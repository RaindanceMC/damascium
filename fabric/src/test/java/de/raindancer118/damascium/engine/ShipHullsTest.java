package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

class ShipHullsTest {
	private final Map<String, Object> samplers = new HashMap<>(Map.of("Sampler0", 7));

	private static AbstractTexture texture(int number) {
		return new AbstractTexture() {
			@Override
			public int getId() {
				return number;
			}

			@Override
			public void load(ResourceManager resources) {
			}
		};
	}

	private void tell() {
		samplers.put("SableCloseSampler", texture(3));
		samplers.put("SableFarSampler", texture(4));
	}

	@Test
	void findsWhatSableTellsTheShader() {
		assertEquals(new ShipHulls.Depths(3, 4), ShipHulls.told(samplers, this::tell));
		assertEquals(7, samplers.get("Sampler0"));
	}

	@Test
	void staysOutOfTheWayWithoutShips() {
		assertNull(ShipHulls.told(samplers, () -> { }));
	}

	/** It just stops telling when the last one is gone. */
	@Test
	void forgetsShipsThatAreGone() {
		tell();
		assertNull(ShipHulls.told(samplers, () -> { }));
	}
}
