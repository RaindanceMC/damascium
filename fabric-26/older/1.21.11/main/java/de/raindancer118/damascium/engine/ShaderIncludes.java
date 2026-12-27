package de.raindancer118.damascium.engine;

import java.io.IOException;
import java.util.regex.Pattern;

/** The files of Minecraft that shaders include. */
final class ShaderIncludes {
	private static final String FILES = "/assets/minecraft/shaders/";
	private static final Pattern LIGHTMAP = Pattern.compile("vec4 minecraft_(sample_lightmap\\(.*?\\n})", Pattern.DOTALL);

	private ShaderIncludes() {}

	/** There is no file for the lightmap yet, what it does stands in the shader for terrain. */
	static String text(String file) throws IOException {
		if (!file.equals("sample_lightmap.glsl")) {
			return AdaptedShaders.read(FILES + "include/" + file);
		}
		var function = LIGHTMAP.matcher(AdaptedShaders.read(FILES + "core/terrain.vsh"));
		if (!function.find()) {
			throw new IOException("Nothing reads the lightmap");
		}
		return "vec4 " + function.group(1) + "\n";
	}
}
