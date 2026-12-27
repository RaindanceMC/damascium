package de.raindancer118.damascium.ground;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;

/** The biomes of Minecraft as a server has them. */
final class Registered {
	private Registered() {}

	static RegistryAccess biomes() {
		var all = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
		Planet.overworld(0).biomes().forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return new RegistryAccess.ImmutableRegistryAccess(List.of(all.freeze()));
	}
}
