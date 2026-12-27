package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.platform.GameFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;

/**
 * Small changes to Minecraft's shaders, made while they are loaded, that spare the graphics card work without a trace in the picture. The
 * shaders of a resource pack stay as they are.
 */
public final class ShaderEdits {
	private static final Pattern INCLUDE = Pattern.compile("#include <damascium:([a-z_]+\\.glsl)>");
	private static final String TERRAIN = "core/terrain";
	private static final String SKY_OCCLUDER = "core/sky_occluder";
	/** Tells terrain.vsh that the pixels want to know what is in front of all fog. */
	private static final String CLEAR_AIR = "CLEAR_AIR";
	private static final String AFTER = "#extension GL_ARB_separate_shader_objects : require\n";

	private static final String FINAL_COLOR = "vec4 calculateFinalColor(vec4 color) {\n";
	private static final String TINT = " * vertexColor;";
	/** Both of them have to be there, or the fog is not the one the proof is about. */
	private static final String HAZE = "color.rgb = mix(color.rgb, FogColor.rgb, fogValue);";
	private static final String BACKGROUND = "float backgroundFogValue = max(environmentalBackgroundValue, renderDistanceValue);";
	private static final String ONLY_HAZE = """
			    #ifndef OIT_ACCUMULATE
			    if (vertexColor.a > 1.97) {
			        float haze = (sphericalVertexDistance - FogEnvironmentalStart) / (FogEnvironmentalEnd - FogEnvironmentalStart);
			        return vec4(mix(color.rgb, FogColor.rgb, max(haze, 0.0)), color.a);
			    }
			    #endif
			""";

	private static final String DIRECTION = "viewDirection = unproject(";
	private static final String ANGLES = """
			layout(std140) uniform SkyOccluderInfo {
			    float OcclusionStartAngle;
			    float OcclusionEndAngle;
			};
			""";
	private static final String ONLY_BELOW = """
			    if (OcclusionStartAngle < 0.0) {
			        gl_Position.z = dot(ModelViewMat[1].xyz, viewDirection) * -0.000001;
			        #ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
			        gl_Position.z -= 1.0;
			        #endif
			    }
			}
			""";

	private ShaderEdits() {}

	/** Where shaders come from. */
	@FunctionalInterface
	public interface Source {
		String get(Identifier id, ShaderType type);
	}

	/**
	 * @param found what the resource packs have, null if nothing
	 * @return what is to be compiled, null if there is nothing
	 */
	public static String edit(String found, Identifier id, ShaderType type, Source all) {
		boolean ours = id.getNamespace().equals("damascium");
		if (ours && id.getPath().equals(TERRAIN)) {
			var pixels = all.get(Identifier.withDefaultNamespace(TERRAIN), ShaderType.FRAGMENT);
			boolean isMinecrafts = pixels != null && pixels.equals(inGame(TERRAIN, ShaderType.FRAGMENT));
			boolean clear = isMinecrafts && hasClearAir(pixels);
			if (type == ShaderType.FRAGMENT) {
				var whole = isMinecrafts && AirEdit.fits(pixels) ? AirEdit.of(pixels) : pixels;
				return clear ? clearAir(whole) : whole;
			}
			var corners = withIncluded(found != null ? found : read("damascium", TERRAIN, type));
			return clear ? corners.replace(AFTER, AFTER + "#define " + CLEAR_AIR + "\n") : corners;
		}
		if (ours) {
			return withIncluded(found != null ? found : read("damascium", id.getPath(), type));
		}
		if (found != null && type == ShaderType.VERTEX && id.equals(Identifier.withDefaultNamespace(SKY_OCCLUDER))
				&& found.equals(inGame(SKY_OCCLUDER, type)) && found.contains(DIRECTION)) {
			return belowTheHorizon(found);
		}
		return found;
	}

	/** Without Fabric API Minecraft does not find what our shaders include either. */
	private static String withIncluded(String source) {
		return source == null ? null : ShaderTexts.withIncludes(INCLUDE.matcher(source).replaceAll("#include \"include/$1\""));
	}

	static boolean hasClearAir(String pixels) {
		return pixels.contains(FINAL_COLOR) && pixels.contains(TINT) && pixels.contains(HAZE) && pixels.contains(BACKGROUND);
	}

	/** Lemma 42 of docs/PROOF.md: most of the fog is for what is far away. */
	static String clearAir(String pixels) {
		return pixels.replace(TINT, " * vec4(vertexColor.rgb, min(vertexColor.a, 1.0));").replace(FINAL_COLOR, FINAL_COLOR + ONLY_HAZE);
	}

	/** Lemma 43 of docs/PROOF.md: what hides the sky does so below the horizon. */
	static String belowTheHorizon(String corners) {
		var text = corners.replace(AFTER, AFTER + ANGLES).stripTrailing();
		return text.substring(0, text.length() - 1) + ONLY_BELOW;
	}

	static String inGame(String path, ShaderType type) {
		return read("minecraft", path, type);
	}

	private static String read(String namespace, String path, ShaderType type) {
		return read("assets/" + namespace + "/shaders/" + path + (type == ShaderType.VERTEX ? ".vsh" : ".fsh"),
				namespace.equals("minecraft"));
	}

	private static String read(String name, boolean isMinecrafts) {
		try (var file = isMinecrafts ? GameFiles.open(name) : ShaderEdits.class.getResourceAsStream("/" + name)) {
			return file == null ? null : new String(file.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException unreadable) {
			throw new UncheckedIOException(unreadable);
		}
	}
}
