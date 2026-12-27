package de.raindancer118.session;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModLoadingException;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.startup.StartupArgs;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/** Starts NeoForge before the first test, as a client. NeoForge's own way to do it is always a server, where most of our mixins are not. */
public final class ClientLoader implements LauncherSessionListener {
	private static final String CONSTANTS = "net.minecraft.SharedConstants";
	private static final String MODS = "net.neoforged.neoforge.client.loading.ClientModLoader";
	private static final String REGISTRIES_OF_26_4 = "net/minecraft/client/core/registries/BuiltInClientRegistries.class";

	private FMLLoader loader;
	private ClassLoader before;

	@Override
	public void launcherSessionOpened(LauncherSession session) {
		var thread = Thread.currentThread();
		before = thread.getContextClassLoader();
		loader = FMLLoader.create(new StartupArgs(Path.of(""), true, Dist.CLIENT, false, new String[0], Set.of(), List.of(), before));
		var mods = loader.getLoadingModList();
		if (mods.hasErrors()) {
			throw new ModLoadingException(mods.getModLoadingIssues());
		}
		try {
			start(CONSTANTS, "tryDetectVersion");
			boolean isOld = loader.getCurrentClassLoader().getResource(REGISTRIES_OF_26_4) == null;
			if (isOld) {
				// Where mods are made, Minecraft checks each draw for rules that players never meet
				find(CONSTANTS).getField("IS_RUNNING_IN_IDE").setBoolean(null, false);
			}
			start("net.minecraft.server.Bootstrap", "bootStrap");
			if (isOld) {
				// Mods still hear of what the client starts with
				start(MODS, "begin");
			}
			start("net.minecraft.client.ClientBootstrap", "bootstrap");
			if (!isOld) {
				start(MODS, "begin");
			}
		} catch (ReflectiveOperationException changed) {
			throw new IllegalStateException("NeoForge starts its client in another way now", changed);
		}
	}

	/** By name, because the loader of the tests must not know Minecraft before NeoForge has changed it. */
	private void start(String type, String method) throws ReflectiveOperationException {
		find(type).getMethod(method).invoke(null);
	}

	private Class<?> find(String type) throws ClassNotFoundException {
		return Class.forName(type, true, loader.getCurrentClassLoader());
	}

	@Override
	public void launcherSessionClosed(LauncherSession session) {
		if (loader != null) {
			loader.close();
			Thread.currentThread().setContextClassLoader(before);
		}
	}
}
