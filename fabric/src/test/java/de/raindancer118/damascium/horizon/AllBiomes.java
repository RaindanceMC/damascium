package de.raindancer118.damascium.horizon;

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

/** Those of Minecraft, as a world would have them. */
final class AllBiomes {
	private AllBiomes() {}

	/** @param isReversed whether they get other numbers than usual */
	static Registry<Biome> load(boolean isReversed) {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var all = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		var elements = new ArrayList<>(VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().toList());
		(isReversed ? elements.reversed() : elements).forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return all.freeze();
	}
}
