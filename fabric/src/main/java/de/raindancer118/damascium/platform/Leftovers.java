package de.raindancer118.damascium.platform;

import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.launch.MappingConfiguration;

/** What the start leaves behind in memory although nobody needs it any more. */
public final class Leftovers {
	private Leftovers() {
	}

	/**
	 * The loader reads the names of everything in Minecraft, 42 MB of them, only to see whether there are any. It reads them again
	 * should a mod ask for one after this. Those that have asked before keep what they got.
	 */
	public static void forgetNames() {
		try {
			var configuration = FabricLauncherBase.getLauncher().getMappingConfiguration();
			var known = MappingConfiguration.class.getDeclaredField("initializedMappings");
			var names = MappingConfiguration.class.getDeclaredField("mappings");
			known.setAccessible(true);
			names.setAccessible(true);
			synchronized (configuration) {
				known.setBoolean(configuration, false);
				names.set(configuration, null);
			}
		} catch (ReflectiveOperationException | LinkageError otherLoader) {
			// Then they stay
		}
	}
}
