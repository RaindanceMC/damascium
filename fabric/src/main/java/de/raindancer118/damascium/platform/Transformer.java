package de.raindancer118.damascium.platform;

import de.raindancer118.damascium.start.ClassList;
import de.raindancer118.damascium.start.TransformerGuests;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** The part of the loader that changes classes with mixins, one after the other. */
public final class Transformer {
	/** Extensions that load no classes. Damascium's own one only looks at finished ones, see ForeignMixins. */
	private static final List<String> FAMILIAR = List.of("org.spongepowered.asm.", "com.llamalad7.mixinextras.",
			"de.raindancer118.damascium.");

	/** The newest MixinExtras that was looked at. What this one and all before it mention from elsewhere is on the list of the tools. */
	static final String KNOWN_EXTRAS = "0.5.5";

	private Transformer() {}

	/** @return somebody whose code may load classes while the transformer is busy with another one */
	public static Optional<String> guest() {
		try {
			// Mods can hang something into it without mentioning that in a file
			var added = ((IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer()).getExtensions()
					.getExtensions().stream().map(each -> each.getClass().getName())
					.filter(name -> FAMILIAR.stream().noneMatch(name::startsWith)).findFirst();
			var loader = FabricLoader.getInstance();
			return added.or(() -> loader.getModContainer("mixinextras").filter(Transformer::needsUnknown)
					.or(() -> loader.getAllMods().stream().filter(Transformer::mayLoadClasses).findFirst())
					.map(mod -> mod.getMetadata().getId()));
		} catch (LinkageError | RuntimeException otherLoader) {
			return Optional.of("unknown loader");
		}
	}

	/** MixinExtras works for the transformer, but the loader treats what it asks for like the classes of any mod. */
	private static boolean needsUnknown(ModContainer extras) {
		try {
			if (extras.getMetadata().getVersion().compareTo(Version.parse(KNOWN_EXTRAS)) <= 0) {
				return false;
			}
			var known = ClassList.read("first");
			for (var folder : extras.getRootPaths()) {
				if (!known.containsAll(TransformerGuests.mentionedIn(folder))) {
					return true;
				}
			}
			return false;
		} catch (IOException | VersionParsingException unreadable) {
			return true;
		}
	}

	private static boolean mayLoadClasses(ModContainer mod) {
		// The same question the loader itself asks for the list of configs
		var configs = ((LoaderModMetadata) mod.getMetadata()).getMixinConfigs(FabricLoader.getInstance().getEnvironmentType());
		return TransformerGuests.mayLoadClasses(configs,
				path -> Files.readAllBytes(mod.findPath(path).orElseThrow(() -> new NoSuchFileException(path))));
	}
}
