package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Minecraft's pipelines for terrain with one change: they read our corners. Fog, blending and depth stay what Minecraft made them. */
public final class Pipelines {
	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");
	static final String FRAME = "Damascium";
	static final String HEADS = "Heads";
	static final String SHAPES = "Shapes";
	static final String LIST = "List";
	static final String BLOCKS = "Blocks";
	static final String VISIBLE = "Visible";
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/terrain");
	private static final VertexFormat SECTION = VertexFormat.builder(1).addAttribute("Section", GpuFormat.RGBA32_SINT).build();
	/** For each of Minecraft's the {@link Reading} and the parts of the {@link Mood}, in one number. */
	private static final Map<RenderPipeline, Int2ObjectMap<RenderPipeline>> ours = new IdentityHashMap<>();
	/** Whether a resource pack moves the corners in its own way. Whatever it does with the colours still happens. */
	private static boolean replaced;
	private static boolean broken;

	/** How a corner knows which one it is. */
	enum Reading {
		/** One instance per section. */
		RUNS("", start()),
		/** Every four corners are the next quad of a list. */
		LIST("_listed",
				start()
						.withUniform(Pipelines.LIST, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
						.withUniform(BLOCKS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_SINT)),
		/** The same, but some of them are gone. */
		CHANGED_LIST("_changed",
				start()
						.withUniform(Pipelines.LIST, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
						.withUniform(BLOCKS, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_SINT)
						.withUniform(VISIBLE, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT));

		private final String suffix;
		private final BindGroupLayout extra;

		Reading(String suffix, BindGroupLayout.Builder extra) {
			this.suffix = suffix;
			this.extra = extra.build();
		}

		private static BindGroupLayout.Builder start() {
			return BindGroupLayout.builder().withUniform(FRAME, UniformType.UNIFORM_BUFFER)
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
	 * @param all what Minecraft compiles while it loads resources.
	 * @return the same and our terrain
	 */
	public static Stream<PipelineCache.Key> withOurs(Stream<PipelineCache.Key> all, ShaderManager.PipelineCompilationContext context) {
		var options = context.options();
		int mood = Mood.expected();
		var both = new ArrayList<PipelineCache.Key>();
		var stages = stages(ChunkSectionLayer.TRANSLUCENT);
		var twins = SwarmPipelines.twins(stages);
		for (var stage : stages) {
			var weather = RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.WEATHER, stage));
			twins.put(weather, List.of(RainPipelines.of(weather)));
		}
		for (var layer : ChunkSectionLayer.values()) {
			for (var stage : stages(layer)) {
				for (boolean mask : new boolean[] {false, true}) {
					var from = layer.pipeline(true, options.improvedFog, options.improvedTransparency, false, stage, mask);
					var some = new ArrayList<>(
							readings(layer).stream().map(reading -> of(layer, from, reading, Mood.of(Layer.of(layer), mood))).toList());
					if (!mask && Settings.get().horizon > 0) {
						FarPainter.kinds(layer, stage).forEach(kind -> some.add(FarPainter.of(kind, from, Mood.ofFar(kind, mood))));
					}
					twins.put(layer.pipeline(context.multidraw(), options.improvedFog, options.improvedTransparency, false, stage, mask),
							some);
				}
			}
		}
		all.forEach(key -> {
			both.add(key);
			for (var twin : twins.getOrDefault(key.pipeline(), List.of())) {
				both.add(new PipelineCache.Key(twin, key.subpass()));
			}
		});
		return both.stream();
	}

	/** Improved transparency draws in stages, everything else has none. */
	static List<OitStage> stages(ChunkSectionLayer layer) {
		var stages = new ArrayList<OitStage>();
		stages.add(null);
		if (layer.translucent()) {
			Collections.addAll(stages, OitStage.values());
		}
		return stages;
	}

	/** What is hidden is only found out for opaque layers, and only with Vulkan. */
	static List<Reading> readings(ChunkSectionLayer layer) {
		return Layer.of(layer) < Layer.OPAQUE && ComputeDevice.of(RenderSystem.getDevice()) != null ? List.of(Reading.values())
				: List.of(Reading.RUNS);
	}

	/** @param parts of the {@link Mood} */
	static RenderPipeline of(ChunkSectionLayer layer, RenderPipeline minecrafts, Reading reading, int parts) {
		int key = parts << 2 | reading.ordinal();
		return ours.computeIfAbsent(minecrafts, any -> new Int2ObjectOpenHashMap<>()).computeIfAbsent(key, any -> {
			var builder = RenderPipeline.builder(everythingOf(minecrafts))
					.withLocation(Identifier.fromNamespaceAndPath("damascium",
							minecrafts.getLocation().getPath() + reading.suffix + Mood.suffix(parts)))
					.withVertexShader(SHADER).withFragmentShader(SHADER).withVertexBinding(0, reading == Reading.RUNS ? SECTION : null)
					.withBindGroupLayout(reading.extra);
			add(builder, parts, true);
			if (reading != Reading.RUNS) {
				builder.withShaderDefine("LISTED");
			}
			if (reading == Reading.CHANGED_LIST) {
				builder.withShaderDefine("CHANGED");
			}
			return switch (QuadPairs.kind(layer)) {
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

	/**
	 * @return begins what a pipeline of ours needs besides {@link #everythingOf Minecraft's}, with the buffer for quads if that has none
	 */
	static BindGroupLayout.Builder missing() {
		return BindGroupLayout.builder();
	}

	static RenderPipeline.Snippet everythingOf(RenderPipeline pipeline) {
		var colors = pipeline.getColorTargetStates().toArray(ColorTargetState[]::new);
		return new RenderPipeline.Snippet(pipeline.getShaders(), Optional.of(pipeline.getShaderDefines()),
				Optional.of(pipeline.getBindGroupLayouts()), colors, colors.length,
				Optional.ofNullable(pipeline.getDepthStencilState()), Optional.of(pipeline.getPolygonMode()),
				Optional.of(pipeline.isCull()),
				pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(pipeline.getPrimitiveTopology()),
				pipeline.pushConstantSize());
	}
}
