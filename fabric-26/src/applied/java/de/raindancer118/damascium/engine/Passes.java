package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Given;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.core.SectionPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryUtil;

/** In which passes {@link LevelRenderer} draws terrain, and what it binds there. */
final class Passes {
	private final GpuDevice device;
	private final Canvas canvas;
	private final List<GpuTextureView> oit = new ArrayList<>();

	Passes(GpuDevice device, Canvas canvas) throws Exception {
		this.device = device;
		this.canvas = canvas;
		for (var format : RenderPassLayouts.OIT.attachmentFormats().subList(2, RenderPassLayouts.OIT.attachmentFormats().size())) {
			oit.add(canvas.target(format));
		}
		var old = RenderSystem.setCurrentPipelineCache(new PipelineCache(RenderSystem.getPipelineBuilder(), shaders()));
		if (old != null) {
			old.close();
		}
	}

	/** @return Minecraft's */
	private static ShaderSource shaders() {
		try (var files = Given.files()) {
			var load = ShaderManager.class.getDeclaredMethod("loadConfigs", ResourceManager.class);
			load.setAccessible(true);
			return (ShaderSource) load.invoke(null, files);
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	static void look(GlobalSettingsUniform globals, Vec3 camera) {
		globals.update(Canvas.SIZE, Canvas.SIZE, 0, 0, 0, 0, camera, false);
	}

	static void copy(GpuDevice device, GpuTexture from, GpuBuffer to) {
		device.createCommandEncoder().copyTextureToBuffer(from, to, 0, 0);
	}

	private ChunkSectionsToRender.ImprovedFogTextures fogTextures(Canvas.Mode mode) {
		return mode.improvedFog()
				? new ChunkSectionsToRender.ImprovedFogTextures(canvas.sky, mode.cloudsInFog() ? canvas.clouds : null,
						mode.cloudsInFog() ? canvas.cloudsDepth : null)
				: null;
	}

	private void layers(RenderPass pass, ChunkSectionsToRender terrain, Canvas.Mode mode, OitStage stage, ChunkSectionLayer... layers) {
		terrain.renderLayers(layers, canvas.sampler, pass, mode.wireframe() ? canvas.withoutHoles : canvas.atlas, canvas.lightmap,
				fogTextures(mode), mode.wireframe(), stage,
				mode.waterMask());
	}

	/** @param any ours is one of Minecraft's here */
	void draw(Object any, Canvas.Mode mode, boolean twice) {
		var terrain = (ChunkSectionsToRender) any;
		RenderSystem.resizeAllAutoStorageIndexBuffers();
		var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		var encoder = device.createCommandEncoder();
		Optional<Vector4fc> background = Optional.of(new Vector4f(1, 0, 1, 1));
		var farthest = OptionalDouble.of(0);
		if (twice && terrain instanceof Terrain ours && ours.start(mode.wireframe())) {
			try (var pass = encoder.createRenderPass(() -> "First", RenderPassLayouts.COLOR_DEPTH, canvas.color, background, canvas.depth,
					farthest)) {
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("WaterMaskSampler", canvas.waterMask, nearest);
				layers(pass, terrain, mode, null, ChunkSectionLayer.SOLID, ChunkSectionLayer.CUTOUT);
			}
			ours.look(canvas.depth);
			background = Optional.empty();
			farthest = OptionalDouble.empty();
		}
		try (var pass = encoder.createRenderPass(() -> "Main", RenderPassLayouts.COLOR_DEPTH, canvas.color, background, canvas.depth,
				farthest)) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("WaterMaskSampler", canvas.waterMask, nearest);
			layers(pass, terrain, mode, null, ChunkSectionLayer.SOLID, ChunkSectionLayer.CUTOUT);
			if (!mode.oit()) {
				layers(pass, terrain, mode, null, ChunkSectionLayer.TRANSLUCENT);
			}
		}
		if (mode.oit()) {
			oit((pass, stage) -> layers(pass, terrain, mode, stage, ChunkSectionLayer.TRANSLUCENT), nearest);
		}
	}

	void weather(boolean isOit, BiConsumer<RenderPass, OitStage> draws) {
		RenderSystem.resizeAllAutoStorageIndexBuffers();
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "Weather", RenderPassLayouts.COLOR_DEPTH, canvas.color,
				Optional.of(new Vector4f(0.4F, 0.5F, 0.3F, 1)), canvas.depth, OptionalDouble.of(0))) {
			RenderSystem.bindDefaultUniforms(pass);
			if (!isOit) {
				draws.accept(pass, null);
			}
		}
		if (isOit) {
			oit(draws, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		}
	}

	private void oit(BiConsumer<RenderPass, OitStage> draws, GpuSampler nearest) {
		var attachments = RenderPassDescriptor.builder(RenderPassLayouts.OIT);
		attachments.withAttachment(canvas.color);
		attachments.withAttachment(canvas.depth);
		for (int i = 0; i < oit.size(); i++) {
			attachments.withAttachmentDontStore(oit.get(i),
					i == 0 ? LevelRenderer.DEPTH_BOUNDS_CLEAR_COLOR : LevelRenderer.ZERO_CLEAR_COLOR);
		}
		try (var pass = device.createCommandEncoder().createRenderPass(attachments.build())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DepthBoundsSampler", oit.get(0));
			pass.setUniform("WaterMaskSampler", canvas.waterMask, nearest);
			pass.setUniform("Bins0", oit.get(2));
			pass.setUniform("Bins1", oit.get(3));
			for (var stage : OitStage.values()) {
				draws.accept(pass, stage);
				if (stage == OitStage.DEPTH_BOUNDS) {
					pass.nextSubpass();
					for (var pipeline : List.of(RenderPipelines.BLIT_DEPTH_BOUNDS, RenderPipelines.OIT_DEPTH_BOUNDS_CULL)) {
						pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
						pass.draw(3, 1, 0, 0);
					}
					pass.setUniform("DepthBoundsSampler", oit.get(1));
				}
				pass.nextSubpass();
			}
			pass.setUniform("AccumulateSampler", oit.get(4));
			pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_COMPOSITE, pass.activeSubpass()));
			pass.draw(3, 1, 0, 0);
		}
	}

	static SectionCompiler compiler(boolean smooth, BlockModels models) {
		return new SectionCompiler(smooth, models.holes(), models.blocks(), models.fluids(), models.colors());
	}

	/**
	 * @param buffers closed by the scene.
	 * @return what Minecraft draws
	 */
	static ChunkSectionsToRender terrain(Scene scene, BlockModels models, List<GpuBuffer> buffers) {
		var draws = new EnumMap<ChunkSectionLayer, List<ChunkSectionsToRender.GpuMultiDrawIndexedIndirect>>(ChunkSectionLayer.class);
		var infos = new ArrayList<DynamicGpuData.ChunkSectionInfo>();
		int most = 0;
		for (var layer : ChunkSectionLayer.values()) {
			draws.put(layer, new ArrayList<>());
		}
		var place = scene.place;
		for (int i : scene.farFirst) {
			var from = scene.inSection(i);
			try (var pack = new SectionBufferBuilderPack()) {
				var results = compiler(true, models).compile(SectionPos.of(place.x, Place.LOWEST + i, place.z),
						place.copy(Place.LOWEST + i), VertexSorting.byDistance((float) from.x, (float) from.y, (float) from.z), pack);
				for (var part : results.renderedLayers.entrySet()) {
					var layer = part.getKey();
					var state = part.getValue().drawState();
					var vertices = buffer(buffers, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, part.getValue().vertexBuffer());
					var order = part.getValue().indexBuffer();
					most = Math.max(most, order == null ? state.indexCount() : 0);
					infos.add(new DynamicGpuData.ChunkSectionInfo(place.x << 4, Place.LOWEST + i << 4, place.z << 4,
							Math.min(1F, (float) (Scene.NOW - scene.since[i]) / Scene.FADE), 0,
							state.vertexCount() / 4 * layer.vertexBufferFaceSize() / 16));
					var command = MemoryUtil.memAlloc(20).putInt(state.indexCount()).putInt(1).putInt(0).putInt(0).putInt(infos.size() - 1)
							.flip();
					draws.get(layer)
							.add(new ChunkSectionsToRender.GpuMultiDrawIndexedIndirect(vertices.slice(),
									order == null ? null : buffer(buffers, GpuBuffer.USAGE_INDEX, order).slice(),
									order == null ? null : state.indexType(),
									buffer(buffers, GpuBuffer.USAGE_INDIRECT_PARAMETERS, command).slice(), 1));
					MemoryUtil.memFree(command);
				}
				results.release();
			}
		}
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(most);
		return new ChunkSectionsToRender.DrawIndirect(
				RenderSystem.getDynamicUniforms().writeTerrainTransform(scene.view, Looks.ATLAS_WIDTH, Looks.atlasHeight), draws, most,
				RenderSystem.getDynamicUniforms().writeChunkSectionsInstanced(infos));
	}

	private static GpuBuffer buffer(List<GpuBuffer> buffers, int usage, ByteBuffer data) {
		var buffer = RenderSystem.getDevice().createBuffer(() -> "theirs", usage, data);
		buffers.add(buffer);
		return buffer;
	}
}
