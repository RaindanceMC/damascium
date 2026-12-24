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

/** Minecraft's entity shaders, and those of resource packs, once more for {@link PartBatch}. */
public final class PartShaders {
	private static final String FOLDER = "shaders/core/";
	private static final String OURS = "damascium_parts/";
	/** What Minecraft sets for every draw. A shader with more gets it from somebody who does not know about our copy. */
	private static final Set<String> KNOWN = Set.of("ModelViewMat", "ProjMat", "TextureMat", "ScreenSize", "ColorModulator",
			"Light0_Direction", "Light1_Direction", "GlintAlpha", "FogStart", "FogEnd", "FogColor", "FogShape", "LineWidth", "GameTime");
	/** How JOML adds up here, it has a switch for that. */
	private static final boolean FMA = org.joml.Math.fma(1 + 0x1p-12F, 1 + 0x1p-12F, -1) != (1 + 0x1p-12F) * (1 + 0x1p-12F) - 1;
	private static final Map<ShaderInstance, Optional<ShaderInstance>> COPIES = new IdentityHashMap<>();
	private static final Map<ShaderInstance, Boolean> MINECRAFTS = new IdentityHashMap<>();

	private PartShaders() {}

	/** Whether {@link PartBatch} can draw this type. */
	static boolean fit(RenderType type) {
		if (GpuFeatures.OLD || !(type instanceof RenderType.CompositeRenderType known) || type.format() != DefaultVertexFormat.NEW_ENTITY
				|| type.mode() != VertexFormat.Mode.QUADS) {
			return false;
		}
		var shader = known.state().shaderState.shader;
		return shader.isPresent() && of(shader.get().get()) != null;
	}

	static ShaderInstance of(ShaderInstance shader) {
		return shader == null ? null : COPIES.computeIfAbsent(shader, PartShaders::copy).orElse(null);
	}

	private static Optional<ShaderInstance> copy(ShaderInstance shader) {
		boolean plain = shader.uniforms.stream().allMatch(uniform -> KNOWN.contains(uniform.getName()))
				&& shader.samplerNames.stream().allMatch(name -> name.matches("Sampler[0-9]+"));
		if (!plain || shader.getName().contains(":")) {
			return Optional.empty();
		}
		try {
			return Optional.of(new ShaderInstance(rewriting(Minecraft.getInstance().getResourceManager()), OURS + shader.getName(),
					shader.getVertexFormat()));
		} catch (IOException | RuntimeException failure) {
			LoggerFactory.getLogger("Damascium").info("Entities with the shader {} are drawn vertex by vertex: {}", shader.getName(),
					failure.getMessage());
			return Optional.empty();
		}
	}

	/** Whether it is Minecraft's own, which nobody changed. What others do with alpha is unknown. */
	static boolean isMinecrafts(ShaderInstance shader) {
		return MINECRAFTS.computeIfAbsent(shader,
				known -> Stream.of(".json", ".vsh", ".fsh")
						.allMatch(end -> Minecraft.getInstance().getResourceManager()
								.getResource(ResourceLocation.withDefaultNamespace(FOLDER + known.getName() + end))
								.filter(file -> file.sourcePackId().equals("vanilla")).isPresent()));
	}

	private static ResourceProvider rewriting(ResourceProvider original) {
		return location -> {
			var path = location.getPath();
			if (!path.startsWith(FOLDER + OURS)) {
				return original.getResource(location);
			}
			return original
					.getResource(ResourceLocation.fromNamespaceAndPath(location.getNamespace(),
							FOLDER + path.substring(FOLDER.length() + OURS.length())))
					.map(resource -> new Resource(resource.source(), () -> {
						String text;
						try (var stream = resource.open()) {
							text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
						}
						return new ByteArrayInputStream(
								(path.endsWith(".json") ? pointed(text) : rewritten(text)).getBytes(StandardCharsets.UTF_8));
					}));
		};
	}

	private static String pointed(String json) {
		var description = JsonParser.parseString(json).getAsJsonObject();
		description.addProperty("vertex", OURS + description.get("vertex").getAsString());
		return description.toString();
	}

	private static String rewritten(String source) throws IOException {
		var text = VertexPulling.rewrite(source, FMA);
		if (text == null) {
			throw new IOException("it reads something entities do not have");
		}
		return text;
	}

	/** The shaders are about to be loaded again, and the models with them. */
	public static void forget() {
		COPIES.values().forEach(copy -> copy.ifPresent(ShaderInstance::close));
		COPIES.clear();
		MINECRAFTS.clear();
		Cubes.forget();
		StaticBlockEntities.forget();
	}
}
