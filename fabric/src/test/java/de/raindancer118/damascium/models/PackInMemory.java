package de.raindancer118.damascium.models;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** A resource pack that only exists in memory. */
final class PackInMemory implements ResourceManager {
	private final Map<ResourceLocation, Resource> all = new LinkedHashMap<>();

	/** @param path below assets/minecraft */
	PackInMemory with(String path, String text) {
		return with(path, text.getBytes(StandardCharsets.UTF_8));
	}

	PackInMemory with(String path, byte[] content) {
		all.put(ResourceLocation.withDefaultNamespace(path), new Resource(null, () -> new ByteArrayInputStream(content)));
		return this;
	}

	/** @param overlays folders in the pack that count more than the rest, the last one most */
	static PackInMemory of(Path zip, String... overlays) throws IOException {
		var files = new PackInMemory();
		try (var pack = new ZipFile(zip.toFile())) {
			for (var folder : Stream.concat(Stream.of(""), Stream.of(overlays).map(overlay -> overlay + "/")).toList()) {
				var start = folder + "assets/minecraft/";
				for (var entry : pack.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(start)).toList()) {
					var name = entry.getName().substring(start.length());
					if (ResourceLocation.tryBuild("minecraft", name) != null) {
						files.with(name, pack.getInputStream(entry).readAllBytes());
					}
				}
			}
		}
		return files;
	}

	@Override
	public Set<String> getNamespaces() {
		return Set.of("minecraft");
	}

	@Override
	public List<Resource> getResourceStack(ResourceLocation file) {
		return getResource(file).stream().toList();
	}

	@Override
	public Map<ResourceLocation, Resource> listResources(String folder, Predicate<ResourceLocation> filter) {
		return all.entrySet().stream().filter(entry -> entry.getKey().getPath().startsWith(folder + "/") && filter.test(entry.getKey()))
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	@Override
	public Map<ResourceLocation, List<Resource>> listResourceStacks(String folder, Predicate<ResourceLocation> filter) {
		return listResources(folder, filter).entrySet().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, entry -> List.of(entry.getValue())));
	}

	@Override
	public Stream<PackResources> listPacks() {
		return Stream.empty();
	}

	@Override
	public Optional<Resource> getResource(ResourceLocation file) {
		return Optional.ofNullable(all.get(file));
	}
}
