package de.raindancer118.damascium.report;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.ReplacedShaders;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.Shading;
import java.util.function.Supplier;
import net.minecraft.SystemReport;
import net.minecraft.client.Minecraft;

/** The lines about Damascium in a crash report. */
public final class OwnReport {
	private OwnReport() {}

	/** What is the same with and without a screen. */
	public static void add(SystemReport report) {
		report.setDetail("Damascium", guarded(OwnReport::version));
	}

	/** @return the version, and what the player or somebody else has changed about it */
	public static String version() {
		return version(Platform.version(), Settings.get(), System.getProperty("damascium.off", ""));
	}

	/** What only a game with a screen has. */
	public static void addPicture(SystemReport report) {
		report.setDetail("Damascium Terrain", guarded(OwnReport::terrain));
		report.setDetail("Damascium Shader Pack", guarded(() -> pack(Shading.selected(), Shading.problem())));
	}

	static String version(String version, Settings settings, String off) {
		var changes = settings.changes();
		return version + ", " + (changes.isEmpty() ? "settings as in a new installation" : changes)
				+ (off.isBlank() ? "" : ", without " + off);
	}

	static String pack(String name, String problem) {
		return name.isEmpty() ? "none" : problem == null ? name : name + ", does not work: " + problem.lines().findFirst().orElse("");
	}

	private static String terrain() {
		if (Engine.current() != null) {
			return Minecraft.getInstance().levelRenderer.getSectionStatistics();
		}
		return ReplacedShaders.terrain() ? "none, a resource pack has shaders of its own" : "none";
	}

	/** The crash may well be the reason why a class of ours cannot be used any more. */
	static String guarded(Supplier<String> detail) {
		try {
			return detail.get();
		} catch (RuntimeException | LinkageError broken) {
			return "unknown, " + broken;
		}
	}
}
