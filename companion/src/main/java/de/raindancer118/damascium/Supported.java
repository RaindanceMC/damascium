package de.raindancer118.damascium;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.slf4j.LoggerFactory;

/** Damascium reaches deep into other mods, so it only changes versions whose insides it knows and leaves others as they are. */
public final class Supported {
	private static final Map<String, VersionRange> RANGES = Map.of(
			"distanthorizons", range("[3.4.0,3.5)"),
			"iris", range("[1.8.14-beta.1,1.9)"),
			"sodium", range("[0.8.0,0.9)"),
			"create", range("[6.0.10,6.1)"));

	private static Set<String> packages;

	private Supported() {}

	/** Names of the mixin packages that apply to the installed mods. */
	public static synchronized Set<String> packages() {
		if (packages == null) {
			var installed = new HashMap<String, String>();
			for (var mod : RANGES.keySet()) {
				var file = LoadingModList.get().getModFileById(mod);
				if (file != null) {
					installed.put(mod, file.versionString());
				}
			}
			packages = packages(installed);
			LoggerFactory.getLogger("damascium").info("Installed: {}, working on: {}", installed, packages);
		}
		return packages;
	}

	static Set<String> packages(Map<String, String> installed) {
		var result = new HashSet<String>();
		result.add("client");
		boolean iris = fits(installed, "iris");
		// With an unknown Iris nobody could tell what its shaders do to a LOD
		if (fits(installed, "distanthorizons") && (iris || !installed.containsKey("iris"))) {
			result.add("dh");
			if (iris) {
				result.add("iris");
			}
		}
		for (var mod : new String[] {"sodium", "create"}) {
			if (fits(installed, mod)) {
				result.add(mod);
			}
		}
		return result;
	}

	private static boolean fits(Map<String, String> installed, String mod) {
		// What follows the plus names the game version and would count as a later release
		return installed.containsKey(mod)
				&& RANGES.get(mod).containsVersion(new DefaultArtifactVersion(installed.get(mod).split("\\+")[0]));
	}

	private static VersionRange range(String range) {
		try {
			return VersionRange.createFromVersionSpec(range);
		} catch (InvalidVersionSpecificationException failure) {
			throw new IllegalArgumentException(failure);
		}
	}
}
