package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ChunkBlocksTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Makes everything anew, as the player and the server do each for themselves, even in the same game. */
	private static Registry<Biome> biomes(boolean isReversed) {
		var all = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		var elements = new ArrayList<>(VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().toList());
		(isReversed ? elements.reversed() : elements).forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return all.freeze();
	}

	@Test
	void biomesOfTheServerAreKnownByTheirName() {
		var ours = biomes(false);
		var servers = biomes(true);
		var world = new ChunkBlocks.World(ours, 0, true, -4, 24);

		for (var biome : servers.holders().toList()) {
			assertNotSame(ours.getOrThrow(biome.key()), biome.value());
			assertEquals(biome.key(), ours.getHolder(world.number(biome)).orElseThrow().key());
		}
	}

	@Test
	void ourOwnBiomesKeepTheirNumbers() {
		var ours = biomes(false);
		var world = new ChunkBlocks.World(ours, 0, true, -4, 24);

		for (var biome : ours.holders().toList()) {
			assertEquals(ours.getId(biome.value()), world.number(biome));
		}
	}
}
