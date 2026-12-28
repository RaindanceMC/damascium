package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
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
	private static final VertexFormat SECTION = VertexFormat.builder(1).addAttribute("Section", GpuFormat.RGBA32_SINT).build();
	/** Minecraft has one pipeline for the edges of all layers, so it needs the kind of pairs as well. */
	private record Key(RenderPipeline minecrafts, int pairs, Reading reading, int parts) {}

	private static final Map<Key, RenderPipeline> ours = new HashMap<>();
	/** Whether a resource pack moves the corners in its own way. Whatever it does with the colours still happens. */
	private static boolean replaced;
	private static boolean broken;

	/** How a corner knows which one it is. */
	enum Reading {
		/** One instance per section. */
		RUNS("", start()),
		/** Every four corners are the next quad of a list. */
		LIST("_listed", start().withUniform(Pipelines.LIST, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
				.withUniform(BLOCKS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_SINT)),
		/** The same, but some of them are gone. */
		CHANGED_LIST("_changed", start().withUniform(Pipelines.LIST, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
				.withUniform(BLOCKS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_SINT)
				.withUniform(VISIBLE, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT));

		private final String suffix;
		private final BindGroupLayout extra;

		Reading(String suffix, BindGroupLayout.Builder extra) {
			this.suffix = suffix;
			this.extra = extra.build();
		}

		private static BindGroupLayout.Builder start() {
			return missing().withUniform(FRAME, UniformType.UNIFORM_BUFFER)
					.withUniform(HEADS, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
					.withUniform(SHAPES, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT);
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
		broken = false;
		SwarmPipelines.begin();
		RainPipelines.begin();
		RainPipelines
				.look(isReplaced(source, "core/particle", ShaderType.VERTEX) || isReplaced(source, "core/particle", ShaderType.FRAGMENT));
		replaced = isReplaced(source, "core/terrain", ShaderType.VERTEX);
		var pixels = source.getShader(Identifier.withDefaultNamespace("core/terrain"), ShaderType.FRAGMENT);
		Mood.look(!Objects.equals(pixels, ShaderEdits.inGame("core/terrain", ShaderType.FRAGMENT)) || !AirEdit.fits(pixels));
		if (replaced) {
			LOGGER.warn("A resource pack has its own shader for terrain, so Minecraft draws it");
		}
	}

	private static boolean isReplaced(ShaderSource source, String shader, ShaderType type) {
		return !Objects.equals(source.getShader(Identifier.withDefaultNamespace(shader), type), ShaderEdits.inGame(shader, type));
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
	 * @param optional what Minecraft compiles while it loads resources, but can do without.
	 * @return the same and our terrain
	 */
	public static List<RenderPipeline> withOurs(List<RenderPipeline> optional) {
		var both = new ArrayList<>(optional);
		int mood = Mood.expected();
		for (var layer : ChunkSectionLayer.values()) {
			int parts = Mood.of(Layer.of(layer), mood);
			readings(layer).forEach(reading -> both.add(of(layer, layer.pipeline(true), reading, parts)));
			both.add(of(layer, RenderPipelines.WIREFRAME_MULTIDRAW, Reading.RUNS, parts));
			for (var stage : layer.translucent() ? OitStage.values() : new OitStage[0]) {
				both.add(of(layer, RenderPipelines.OIT_TERRAIN_MULTIDRAW.getPipeline(stage), Reading.RUNS, parts));
			}
			if (Settings.get().horizon > 0) {
				FarPainter.kinds(layer, null).forEach(kind -> both.add(FarPainter.of(kind, layer.pipeline(true), Mood.ofFar(kind, mood))));
				for (var stage : layer.translucent() ? OitStage.values() : new OitStage[0]) {
					var from = RenderPipelines.OIT_TERRAIN_MULTIDRAW.getPipeline(stage);
					FarPainter.kinds(layer, stage).forEach(kind -> both.add(FarPainter.of(kind, from, Mood.ofFar(kind, mood))));
				}
			}
		}
		var stages = new ArrayList<OitStage>(List.of(OitStage.values()));
		stages.add(null);
		SwarmPipelines.twins(stages).values().forEach(both::addAll);
		both.add(RainPipelines.of(RenderPipelines.WEATHER));
		for (var stage : OitStage.values()) {
			both.add(RainPipelines.of(RenderPipelines.OIT_WEATHER.getPipeline(stage)));
		}
		return both;
	}

	/** What is hidden is only found out for opaque layers, and only with Vulkan. */
	static List<Reading> readings(ChunkSectionLayer layer) {
		return Layer.of(layer) < Layer.OPAQUE && ComputeDevice.of(RenderSystem.getDevice()) != null ? List.of(Reading.values())
				: List.of(Reading.RUNS);
	}

	/** @param parts of the {@link Mood} */
	static RenderPipeline of(ChunkSectionLayer layer, RenderPipeline minecrafts, Reading reading, int parts) {
		return ours.computeIfAbsent(new Key(minecrafts, QuadPairs.kind(layer), reading, parts), key -> {
			var edges = minecrafts == RenderPipelines.WIREFRAME_MULTIDRAW ? "_" + key.pairs : "";
			// Before 26.4 Minecraft tinted the corners in whole numbers, and the shader only got the result
			var builder = RenderPipeline.builder(everythingOf(minecrafts))
					.withLocation(Identifier.fromNamespaceAndPath("damascium",
							minecrafts.getLocation().getPath() + edges + reading.suffix + Mood.suffix(parts)))
					.withVertexShader(SHADER).withBindGroupLayout(reading.extra).withShaderDefine("WHOLE_NUMBERS");
			if ((parts & Mood.AIR) != 0) {
				builder.withFragmentShader(SHADER);
			}
			add(builder, parts, true);
			if (reading == Reading.RUNS) {
				builder.withVertexBinding(0, SECTION);
			} else {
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

	/** Adds what parts of the {@link Mood} need, see {@link Mood#tell}. */
	static void add(RenderPipeline.Builder builder, int parts, boolean isNearby) {
		if (parts == 0) {
			return;
		}
		var inputs = BindGroupLayout.builder().withUniform(Mood.NUMBERS, UniformType.UNIFORM_BUFFER);
		if ((parts & Mood.CLOUDED) != 0) {
			inputs.withUniform("CloudMap", UniformType.COMBINED_IMAGE_SAMPLER);
		}
		if ((parts & (Mood.MIRROR | Mood.SWAY)) != 0 && isNearby) {
			inputs.withUniform(Mood.KINDS, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT);
		}
		if ((parts & Mood.MIRROR) != 0) {
			inputs.withUniform("Night", UniformType.COMBINED_IMAGE_SAMPLER);
		}
		builder.withBindGroupLayout(inputs.build());
		Mood.defines(parts).forEach(builder::withShaderDefine);
	}

	/** @return begins what a pipeline of ours needs besides {@link #everythingOf Minecraft's}, whose corners come as attributes */
	static BindGroupLayout.Builder missing() {
		return BindGroupLayout.builder().withUniform(QUADS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT);
	}

	/** Except for what Minecraft's own corners look like. */
	static RenderPipeline.Snippet everythingOf(RenderPipeline pipeline) {
		var colors = pipeline.getColorTargetStates().toArray(ColorTargetState[]::new);
		return new RenderPipeline.Snippet(pipeline.getShaders(), Optional.of(pipeline.getShaderDefines()),
				Optional.of(pipeline.getBindGroupLayouts()), colors, colors.length,
				Optional.ofNullable(pipeline.getDepthStencilState()), Optional.of(pipeline.getPolygonMode()),
				Optional.of(pipeline.isCull()),
				new VertexFormat[pipeline.getVertexFormatBindings().size()], Optional.of(pipeline.getPrimitiveTopology()),
				pipeline.pushConstantSize());
	}
}
