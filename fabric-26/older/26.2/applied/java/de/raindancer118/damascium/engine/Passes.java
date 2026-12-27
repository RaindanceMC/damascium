package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Given;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

/** In which passes {@link LevelRenderer} draws terrain, and what it binds there. */
final class Passes {
	/** @param sections one per draw */
	private record Minecrafts(EnumMap<ChunkSectionLayer, List<RenderPass.Draw<GpuBufferSlice[]>>> draws, int most,
			GpuBufferSlice[] sections) {}

	private final GpuDevice device;
	private final Canvas canvas;

	Passes(GpuDevice device, Canvas canvas) {
		this.device = device;
		this.canvas = canvas;
		ShaderSource shaders;
		try (var files = Given.files()) {
			shaders = Given.shaders(files);
		}
		for (var pipeline : RenderPipelines.getStaticPipelines()) {
			boolean isUsed = pipeline.getVertexShader().getPath().equals("core/terrain")
					|| pipeline.getLocation().getNamespace().equals("damascium");
			if (isUsed && !device.precompilePipeline(pipeline, shaders).isValid()) {
				throw new AssertionError(pipeline.getLocation() + " does not compile");
			}
		}
	}

	static void look(GlobalSettingsUniform globals, Vec3 camera) {
		globals.update(Canvas.SIZE, Canvas.SIZE, 0, 0, DeltaTracker.ZERO, 0, camera, false);
	}

	static void copy(GpuDevice device, GpuTexture from, GpuBuffer to) {
		device.createCommandEncoder().copyTextureToBuffer(from, to, 0, () -> {
		}, 0);
	}

	/** There is no other way for what lies behind something translucent, and no water mask. */
	void draw(Object terrain, Canvas.Mode mode, boolean twice) {
		device.createCommandEncoder().clearColorAndDepthTextures(canvas.color.texture(), new Vector4f(1, 0, 1, 1), canvas.depth.texture(),
				0);
		for (var group : ChunkSectionLayerGroup.values()) {
			if (terrain instanceof Minecrafts theirs) {
				draw(theirs, group, mode);
			} else if (twice) {
				((Terrain) terrain).draw(group, atlas(mode), canvas.sampler, canvas.lightmap, mode.wireframe(), canvas.color, canvas.depth);
			} else {
				((Terrain) terrain).pass(group, atlas(mode), canvas.sampler, canvas.lightmap, mode.wireframe(), canvas.color, canvas.depth);
			}
		}
	}

	private GpuTextureView atlas(Canvas.Mode mode) {
		return mode.wireframe() ? canvas.withoutHoles : canvas.atlas;
	}

	private void draw(Minecrafts terrain, ChunkSectionLayerGroup group, Canvas.Mode mode) {
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var corners = terrain.most == 0 ? null : order.getBuffer(terrain.most);
		try (var pass = device.createCommandEncoder().createRenderPass(group::label, canvas.color, Optional.empty(), canvas.depth,
				OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("Sampler0", atlas(mode), canvas.sampler);
			pass.bindTexture("Sampler2", canvas.lightmap, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			for (var layer : group.layers()) {
				if (!terrain.draws.get(layer).isEmpty()) {
					pass.setPipeline(mode.wireframe() ? RenderPipelines.WIREFRAME : layer.pipeline());
					pass.drawMultipleIndexed(terrain.draws.get(layer), corners, order.type(), List.of("ChunkSection"), terrain.sections);
				}
			}
		}
	}

	static SectionCompiler compiler(boolean smooth, BlockModels models) {
		return new SectionCompiler(smooth, models.holes(), models.blocks(), models.fluids(), models.colors());
	}

	/**
	 * @param buffers closed by the scene.
	 * @return what Minecraft draws
	 */
	static Object terrain(Scene scene, BlockModels models, List<GpuBuffer> buffers) {
		var draws = new EnumMap<ChunkSectionLayer, List<RenderPass.Draw<GpuBufferSlice[]>>>(ChunkSectionLayer.class);
		var infos = new ArrayList<DynamicUniforms.ChunkSectionInfo>();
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
					var state = part.getValue().drawState();
					var order = part.getValue().indexBuffer();
					most = Math.max(most, order == null ? state.indexCount() : 0);
					int section = infos.size();
					infos.add(new DynamicUniforms.ChunkSectionInfo(scene.view, place.x << 4, Place.LOWEST + i << 4, place.z << 4,
							Math.min(1F, (float) (Scene.NOW - scene.since[i]) / Scene.FADE),
							Looks.ATLAS_WIDTH, Looks.atlasHeight));
					draws.get(part.getKey())
							.add(new RenderPass.Draw<>(0, buffer(buffers, GpuBuffer.USAGE_VERTEX, part.getValue().vertexBuffer()),
									order == null ? null : buffer(buffers, GpuBuffer.USAGE_INDEX, order),
									order == null ? null : state.indexType(), 0, state.indexCount(), 0,
									(sections, uploader) -> uploader.upload("ChunkSection", sections[section])));
				}
				results.release();
			}
		}
		return new Minecrafts(draws, most,
				RenderSystem.getDynamicUniforms().writeChunkSections(infos.toArray(DynamicUniforms.ChunkSectionInfo[]::new)));
	}

	private static GpuBuffer buffer(List<GpuBuffer> buffers, int usage, ByteBuffer data) {
		var buffer = RenderSystem.getDevice().createBuffer(() -> "theirs", usage, data);
		buffers.add(buffer);
		return buffer;
	}
}
