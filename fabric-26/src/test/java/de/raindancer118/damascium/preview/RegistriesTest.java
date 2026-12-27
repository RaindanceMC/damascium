package de.raindancer118.damascium.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import org.junit.jupiter.api.Test;

class RegistriesTest {
	/** In the title screen nobody has sent them. */
	@Test
	void theFilesOfTheGameAreEnoughForAWorld() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var known = de.raindancer118.damascium.preview.Registries.load().join();
		var all = known.all();
		assertTrue(all.lookupOrThrow(Registries.BIOME).get(Biomes.SNOWY_SLOPES).isPresent());
		assertTrue(all.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD).value().hasSkyLight());
		assertTrue(all.lookupOrThrow(Registries.BLOCK).size() > 1000);
		known.describeItems();
		assertEquals(1, Items.IRON_HELMET.getDefaultInstance().getCount());
	}
}
