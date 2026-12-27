package de.raindancer118.damascium;

import java.util.HashMap;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;

/** What items are made of is only known once there is a world. */
public final class Components {
	private static boolean areBound;

	private Components() {}

	public static void bind() {
		if (!areBound) {
			areBound = true;
			var world = VanillaRegistries.createWorldLookup();
			var all = new HashMap<ResourceKey<?>, HolderLookup.RegistryLookup<?>>();
			// Some are in both
			Stream.concat(world.listRegistries(), VanillaRegistries.createReloadableLookup(world).listRegistries())
					.forEach(registry -> all.putIfAbsent(registry.key(), registry));
			var registries = HolderLookup.Provider.create(all.values().stream());
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(items -> items.apply());
		}
	}
}
