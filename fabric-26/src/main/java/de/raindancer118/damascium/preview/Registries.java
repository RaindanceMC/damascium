package de.raindancer118.damascium.preview;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.Util;
import net.minecraft.world.item.Items;

/**
 * What a server would send when somebody joins.
 *
 * @param tagged the same with all tags, null if the game has them already
 */
record Registries(RegistryAccess.Frozen all, HolderLookup.Provider tagged) {
	/** From the game's own files. */
	static CompletableFuture<Registries> load() {
		return CompletableFuture.supplyAsync(() -> {
			var pack = ServerPacksSource.createVanillaPackSource().fullResources();
			try (var files = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
				var layers = RegistryLayer.createRegistryAccess();
				var fixed = layers.getLayer(RegistryLayer.STATIC);
				var known = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.WORLD),
						TagLoader.loadTagsForExistingRegistries(files, fixed));
				var loaded = RegistryDataLoader.load(files, known, RegistryDataLoader.SYNCHRONIZED_REGISTRIES, Runnable::run).join();
				var all = Stream.concat(fixed.registries(), loaded.registries()).map(entry -> entry.value()).toList();
				return new Registries(new RegistryAccess.ImmutableRegistryAccess(all).freeze(),
						HolderLookup.Provider.create(Stream.concat(known.stream(), loaded.listRegistries())));
			}
		}, Util.backgroundExecutor());
	}

	/** What items are made of is only known once somebody has joined a world. The next world overwrites it. */
	void describeItems() {
		if (tagged != null && !Items.COMPASS.builtInRegistryHolder().areComponentsBound()) {
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(tagged).forEach(items -> items.apply());
		}
	}
}
