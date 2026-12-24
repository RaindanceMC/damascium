package de.raindancer118.damascium.batch;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.engine.GpuFeatures;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.slf4j.LoggerFactory;

/**
 * Copies of the shaders for entities, from Minecraft or a resource pack, that work with {@link PartBatch}. They read the vertices from the
 * graphics card by themselves, and are the same apart from that. Lemma 4 of docs/PROOF.md.
 */
public final class PartShaders {
	private static final String FOLDER = "shaders/core/";
	/** A folder within the other one that does not exist. What is asked for there gets rewritten. */
	private static final String COPIES_FOLDER = "damascium_parts/";
	/** What Minecraft sets for every draw. A shader with more gets it from somebody who does not know about the copy. */
	private static final Set<String> KNOWN_UNIFORMS = Set.of("ModelViewMat", "ProjMat", "TextureMat", "ScreenSize", "ColorModulator",
			"Light0_Direction", "Light1_Direction", "GlintAlpha", "FogStart", "FogEnd", "FogColor", "FogShape", "LineWidth", "GameTime");
	/** Whether JOML adds up without rounding in between. It has a switch for that, and the shader has to do the same. */
	private static final boolean USES_FMA = org.joml.Math.fma(1 + 0x1p-12F, 1 + 0x1p-12F, -1) != (1 + 0x1p-12F) * (1 + 0x1p-12F) - 1;
	/** Empty for shaders that cannot be copied. */
	private static final Map<ShaderInstance, Optional<ShaderInstance>> COPIES = new IdentityHashMap<>();
	private static final Map<ShaderInstance, Boolean> ARE_VANILLA = new IdentityHashMap<>();

	private PartShaders() {}

	/** @return whether {@link PartBatch} can draw this type */
	static boolean isSupported(RenderType type) {
		if (GpuFeatures.OLD || !(type instanceof RenderType.CompositeRenderType composite)
				|| type.format() != DefaultVertexFormat.NEW_ENTITY || type.mode() != VertexFormat.Mode.QUADS) {
			return false;
		}
		var shader = composite.state().shaderState.shader;
		return shader.isPresent() && copyOf(shader.get().get()) != null;
	}

	/** @return null if the shader cannot be copied */
	static ShaderInstance copyOf(ShaderInstance shader) {
		return shader == null ? null : COPIES.computeIfAbsent(shader, PartShaders::createCopy).orElse(null);
	}

	private static Optional<ShaderInstance> createCopy(ShaderInstance shader) {
		boolean isOrdinary = shader.uniforms.stream().allMatch(uniform -> KNOWN_UNIFORMS.contains(uniform.getName()))
				&& shader.samplerNames.stream().allMatch(name -> name.matches("Sampler[0-9]+"));
		if (!isOrdinary || shader.getName().contains(":")) {
			return Optional.empty();
		}
		try {
			return Optional.of(new ShaderInstance(rewriting(Minecraft.getInstance().getResourceManager()),
					COPIES_FOLDER + shader.getName(), shader.getVertexFormat()));
		} catch (IOException | RuntimeException failure) {
			LoggerFactory.getLogger("Damascium").info("Entities with the shader {} are drawn vertex by vertex: {}", shader.getName(),
					failure.getMessage());
			return Optional.empty();
		}
	}

	/** @return whether all files of the shader come from Minecraft itself. What those of a resource pack do with alpha is unknown. */
	static boolean isVanilla(ShaderInstance shader) {
		return ARE_VANILLA.computeIfAbsent(shader,
				any -> Stream.of(".json", ".vsh", ".fsh")
						.allMatch(end -> Minecraft.getInstance().getResourceManager()
								.getResource(ResourceLocation.withDefaultNamespace(FOLDER + any.getName() + end))
								.filter(file -> file.sourcePackId().equals("vanilla")).isPresent()));
	}

	/** @return a source of files that also has those in {@link #COPIES_FOLDER}, made from the originals */
	private static ResourceProvider rewriting(ResourceProvider original) {
		return location -> {
			var path = location.getPath();
			if (!path.startsWith(FOLDER + COPIES_FOLDER)) {
				return original.getResource(location);
			}
			var originalPath = FOLDER + path.substring(FOLDER.length() + COPIES_FOLDER.length());
			return original.getResource(ResourceLocation.fromNamespaceAndPath(location.getNamespace(), originalPath))
					.map(file -> new Resource(file.source(), () -> {
						String text;
						try (var stream = file.open()) {
							text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
						}
						var rewritten = path.endsWith(".json") ? rewriteDescription(text) : rewriteVertexShader(text);
						return new ByteArrayInputStream(rewritten.getBytes(StandardCharsets.UTF_8));
					}));
		};
	}

	private static String rewriteDescription(String json) {
		var description = JsonParser.parseString(json).getAsJsonObject();
		description.addProperty("vertex", COPIES_FOLDER + description.get("vertex").getAsString());
		return description.toString();
	}

	private static String rewriteVertexShader(String source) throws IOException {
		var text = VertexPulling.rewrite(source, USES_FMA);
		if (text == null) {
			throw new IOException("it reads something entities do not have");
		}
		return text;
	}

	/** Has to be called before the shaders are loaded again, and the models with them. */
	public static void clear() {
		COPIES.values().forEach(copy -> copy.ifPresent(ShaderInstance::close));
		COPIES.clear();
		ARE_VANILLA.clear();
		Cubes.clear();
		StaticBlockEntities.invalidate();
	}
}
