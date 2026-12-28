package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Minecraft's pipelines for terrain with one change: they read our corners. Fog, blending and depth stay what Minecraft made them. */
public final class Pipelines {
	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");
	static final String FRAME = "Damascium";
	static final String LIST = "List";
	static final String BLOCKS = "Blocks";
	static final String VISIBLE = "Visible";
	static final String QUADS = "TerrainVertexBuffer";
	static final String HEADS = "Heads";
	static final String SHAPES = "Shapes";
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/terrain");
	/** Minecraft has one pipeline for the edges of all layers, so it needs the kind of pairs as well. */
	private record Key(RenderPipeline minecrafts, int pairs, Reading reading, int parts) {}

	private static final Map<Key, RenderPipeline> ours = new HashMap<>();
	/** Whether a resource pack moves the corners in its own way. Whatever it does with the colours still happens. */
	private static boolean replaced;
	private static boolean broken;

	/** How a corner knows which one it is. */
	enum Reading {
		/** One instance per section. */
		RUNS("", HEADS, QUADS, SHAPES),
		/** Every four corners are the next quad of a list. */
		LIST("_listed", HEADS, QUADS, SHAPES, Pipelines.LIST, BLOCKS),
		/** The same, but some of them are gone. */
		CHANGED_LIST("_changed", HEADS, QUADS, SHAPES, Pipelines.LIST, BLOCKS, VISIBLE);

		private final String suffix;
		private final List<String> buffers;

		/** @param buffers that corners read from */
		Reading(String suffix, String... buffers) {
			this.suffix = suffix;
			this.buffers = List.of(buffers);
		}
	}

	private Pipelines() {}

	/** @return whether the terrain can be drawn with them. Changes when resources are loaded */
	static boolean work() {
		return !replaced && !broken;
	}

	/** @return whether a resource pack has its own shader for terrain */
	public static boolean areReplaced() {
		return replaced;
	}

	/** @param source with the shaders that are in use from now on */
	public static void look(ShaderSource source) {
		RainPipelines.look(isReplaced(source, "particle", ShaderType.VERTEX) || isReplaced(source, "particle", ShaderType.FRAGMENT));
		replaced = isReplaced(source, "terrain", ShaderType.VERTEX);
		Mood.look(isReplaced(source, "terrain", ShaderType.FRAGMENT)
				|| !AirEdit.fits(source.get(Identifier.withDefaultNamespace("core/terrain"), ShaderType.FRAGMENT)));
		if (replaced) {
			LOGGER.warn("A resource pack has its own shader for terrain, so Minecraft draws it");
		}
	}

	private static boolean isReplaced(ShaderSource source, String file, ShaderType type) {
		var shader = source.get(Identifier.withDefaultNamespace("core/" + file), type);
		return shader == null || !bare(shader).equals(original(file + (type == ShaderType.VERTEX ? ".vsh" : ".fsh")));
	}

	private static String original(String file) {
		try {
			return bare(AdaptedShaders.whole("/assets/minecraft/shaders/core/" + file));
		} catch (IOException unreadable) {
			return null;
		}
	}

	/** Minecraft notes in the text which line comes from where. */
	private static String bare(String shader) {
		return shader.replaceAll("(?m)^(#line .*|/\\*#version.*\\*/|#version.*)$", "").replaceAll("\\s+", "");
	}

	/** @return whether the pipeline is one of these, and Minecraft gets along without it */
	public static boolean gaveUp(Identifier location) {
		if (!location.getNamespace().equals(SHADER.getNamespace())) {
			return false;
		}
		if (SwarmPipelines.gaveUp(location) || RainPipelines.gaveUp(location)) {
			return true;
		}
		broken = true;
		LOGGER.error("The graphics card does not take {}, so Minecraft draws the terrain", location);
		return true;
	}

	/**
	 * @param needed what Minecraft compiles while it loads resources.
	 * @return the same and our terrain
	 */
	public static List<RenderPipeline> withOurs(List<RenderPipeline> needed) {
		broken = false;
		SwarmPipelines.begin();
		RainPipelines.begin();
		var both = new ArrayList<>(needed);
		int mood = Mood.expected();
		for (var layer : ChunkSectionLayer.values()) {
			int parts = Mood.of(Layer.of(layer), mood);
			readings(layer).forEach(reading -> both.add(of(layer, layer.pipeline(), reading, parts)));
			both.add(of(layer, RenderPipelines.WIREFRAME, Reading.RUNS, parts));
		}
		if (Settings.get().horizon > 0) {
			both.addAll(FarPainter.pipelines(mood));
		}
		SwarmPipelines.twins(Collections.singletonList(null)).values().forEach(both::addAll);
		both.add(RainPipelines.of(RenderPipelines.WEATHER_DEPTH_WRITE));
		both.add(RainPipelines.of(RenderPipelines.WEATHER_NO_DEPTH_WRITE));
		return both;
	}

	/** Adds what parts of the {@link Mood} need, see {@link Mood#tell}. */
	static void add(RenderPipeline.Builder builder, int parts, boolean isNearby) {
		if (parts == 0) {
			return;
		}
		builder.withUniform(Mood.NUMBERS, UniformType.UNIFORM_BUFFER);
		if ((parts & Mood.CLOUDED) != 0) {
			builder.withSampler("CloudMap");
		}
		if ((parts & (Mood.MIRROR | Mood.SWAY)) != 0 && isNearby) {
			reading(builder, List.of(Mood.KINDS));
		}
		if ((parts & Mood.MIRROR) != 0) {
			builder.withSampler("Night");
		}
		Mood.defines(parts).forEach(builder::withShaderDefine);
	}

	/** @param buffers that shaders read numbers from */
	static RenderPipeline.Builder reading(RenderPipeline.Builder builder, List<String> buffers) {
		// DirectDraws corrects the format, Minecraft has none with more than one byte per number
		buffers.forEach(buffer -> builder.withUniform(buffer, UniformType.TEXEL_BUFFER, TextureFormat.RED8I));
		return builder;
	}

	/** What is hidden is only found out for opaque layers, and only if the card can. */
	static List<Reading> readings(ChunkSectionLayer layer) {
		return Layer.of(layer) < Layer.OPAQUE && ComputeDevice.of(RenderSystem.getDevice()) != null ? List.of(Reading.values())
				: List.of(Reading.RUNS);
	}

	/** @param parts of the {@link Mood} */
	static RenderPipeline of(ChunkSectionLayer layer, RenderPipeline minecrafts, Reading reading, int parts) {
		return ours.computeIfAbsent(new Key(minecrafts, QuadPairs.kind(layer), reading, parts), key -> {
			var edges = minecrafts == RenderPipelines.WIREFRAME ? "_" + key.pairs : "";
			// Before 26.4 Minecraft tinted the corners in whole numbers, and the shader only got the result. Before 26.3 sections appeared
			// as one
			var builder = PipelineCopy.from(minecrafts)
					.withLocation(Identifier.fromNamespaceAndPath("damascium",
							minecrafts.getLocation().getPath() + edges + reading.suffix + Mood.suffix(parts)))
					.withVertexShader(SHADER).withFragmentShader(SHADER).withUniform(FRAME, UniformType.UNIFORM_BUFFER)
					.withShaderDefine("WHOLE_NUMBERS").withShaderDefine("AS_ONE");
			reading(builder, reading.buffers).withVertexFormat(reading == Reading.RUNS ? PipelineCopy.SECTION : DefaultVertexFormat.EMPTY,
					minecrafts.getVertexFormatMode());
			add(builder, parts, true);
			if (reading != Reading.RUNS) {
				builder.withShaderDefine("LISTED");
			}
			if (reading == Reading.CHANGED_LIST) {
				builder.withShaderDefine("CHANGED");
			}
			return switch (key.pairs) {
				case QuadPairs.FLOWER -> builder.withShaderDefine("FLOWERS").build();
				case QuadPairs.WATER -> builder.withShaderDefine("WATER").withShaderDefine("BACK", Version.BACK).build();
				default -> builder.build();
			};
		});
	}
}
