package de.raindancer118.damascium.platform;

import de.raindancer118.damascium.start.TransformerGuests;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/** The part of the loader that changes classes with mixins, one after the other. */
public final class Transformer {
	/** Extensions that load no classes. Damascium's own one only looks at finished ones, see ForeignMixins. */
	private static final List<String> FAMILIAR = List.of("org.spongepowered.asm.", "com.llamalad7.mixinextras.",
			"de.raindancer118.damascium.");

	private Transformer() {}

	/** @return somebody whose code may load classes while the transformer is busy with another one */
	public static Optional<String> guest() {
		try {
			// Mods can hang something into it without mentioning that in a file
			var added = ((IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer()).getExtensions()
					.getExtensions().stream().map(each -> each.getClass().getName())
					.filter(name -> FAMILIAR.stream().noneMatch(name::startsWith)).findFirst();
			return added.or(() -> FabricLoader.getInstance().getAllMods().stream().filter(Transformer::mayLoadClasses)
					.map(mod -> mod.getMetadata().getId()).findFirst());
		} catch (LinkageError | RuntimeException otherLoader) {
			return Optional.of("unknown loader");
		}
	}

	private static boolean mayLoadClasses(ModContainer mod) {
		// The same question the loader itself asks for the list of configs
		var configs = ((LoaderModMetadata) mod.getMetadata()).getMixinConfigs(FabricLoader.getInstance().getEnvironmentType());
		return TransformerGuests.mayLoadClasses(configs,
				path -> Files.readAllBytes(mod.findPath(path).orElseThrow(() -> new NoSuchFileException(path))));
	}
}
