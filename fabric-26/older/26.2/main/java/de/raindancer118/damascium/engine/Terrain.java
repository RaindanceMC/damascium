package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.joml.Matrix4f;

/** The terrain of one frame. Minecraft draws it whenever it would have drawn its own. */
public final class Terrain {
	enum Step {
		/** All that is in view, hidden or not. */
		RUNS,
		/** What the last frame found, as nothing has changed since. */
		SAME,
		/** Can start with what the last frame found, if somebody asks for it. */
		PLANNED,
		/** Draws what the last frame found. */
		KNOWN,
		/** Draws what else is visible. */
		NEW
	}

	/** What Minecraft's shaders need to know about a section, the same for all of them. */
	private final GpuBufferSlice transform;
	private final int indices;
	private final ComputeRenderer renderer;
	private final Visibility visibility;
	private final GpuBufferSlice frame;
	private final QuadMemory memory;
	private final GpuBuffer sections;
	private Step step;
	private GpuBufferSlice[] draws;
	private final ViewFrustum frustum;
	private final boolean isNear;
	private final GpuStopwatch watch;
	/** Null if nothing is drawn beyond the render distance. */
	private FarPainter far;

	/**
	 * @param draws per layer, null if there are none. Only for {@link Step#RUNS}.
	 * @param watch null if nobody wants to know how long it takes
	 */
	Terrain(GpuBufferSlice transform, int indices, ComputeRenderer renderer, Visibility visibility, GpuBufferSlice frame, QuadMemory memory,
			GpuBuffer sections, Step step, GpuBufferSlice[] draws,
			ViewFrustum frustum, boolean isNear, GpuStopwatch watch) {
		this.transform = transform;
		this.indices = indices;
		this.renderer = renderer;
		this.visibility = visibility;
		this.frame = frame;
		this.memory = memory;
		this.sections = sections;
		this.step = step;
		this.draws = draws;
		this.frustum = frustum;
		this.isNear = isNear;
		this.watch = watch;
	}

	/** @param far draws what comes behind it, or null */
	public void goOnWith(FarPainter far) {
		this.far = far;
	}

	/**
	 * @param wireframe whether only the edges are drawn. They are there even if a quad covers no pixel, so nothing may be left out
	 * @return whether the opaque layers should be drawn in a pass of their own first, after everything that belongs behind them. Then
	 * {@link #look} has to follow, and in the next pass they are drawn once more. See docs/PROOF.md, theorem 1
	 */
	public boolean start(boolean wireframe) {
		if (step != Step.PLANNED || wireframe) {
			return false;
		}
		step = Step.KNOWN;
		return true;
	}

	/**
	 * Finds out what is visible. Between two passes.
	 * @param depth what the first one left
	 */
	public void look(GpuTextureView depth) {
		renderer.test(depth);
		step = Step.NEW;
	}

	/** Once {@link #look} has found everything that can be seen, all of that is drawn next, not only what is new. */
	void showAll() {
		if (step == Step.NEW) {
			step = Step.KNOWN;
		}
	}

	Step step() {
		return step;
	}

	/** Like {@link ChunkSectionsToRender#renderGroup}, but the opaque layers may take two passes. */
	public void draw(ChunkSectionLayerGroup group, GpuTextureView atlas, GpuSampler sampler, GpuTextureView light, boolean wireframe,
			GpuTextureView color, GpuTextureView depth) {
		if (group == ChunkSectionLayerGroup.OPAQUE && start(wireframe)) {
			pass(group, atlas, sampler, light, wireframe, color, depth);
			look(depth);
		}
		pass(group, atlas, sampler, light, wireframe, color, depth);
	}

	/** Behind what a shader pack has drawn, if that leaves out everything far away. */
	void paintBeyond(GpuTextureView atlas, GpuSampler sampler, GpuTextureView light, GpuTextureView color, GpuTextureView depth) {
		if (far == null) {
			return;
		}
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Damascium far terrain", color,
				Optional.empty(), depth, OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("Sampler0", atlas, sampler);
			pass.bindTexture("Sampler2", light, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			beyond(FarDraws.Kind.SOLID, ChunkSectionLayer.SOLID, pass);
			beyond(FarDraws.Kind.PLANTS, ChunkSectionLayer.SOLID, pass);
			beyond(FarDraws.Kind.CLEAR, ChunkSectionLayer.TRANSLUCENT, pass);
		}
	}

	/** Nothing can be written once a layer is being drawn. */
	void settle() {
		if (step == Step.PLANNED) {
			step = Step.RUNS;
			draws = renderer.listInView(frustum, isNear);
		}
	}

	int indices() {
		return indices;
	}

	/** Draws one layer with a shader pack. */
	void drawWith(TerrainPasses passes, PackPainter.Part part, int layer, Matrix4f view, Matrix4f projection) {
		boolean isListed = step != Step.RUNS && layer < Layer.OPAQUE;
		var commands = commands(layer);
		if (commands != null) {
			int reading = !isListed ? PackPainter.RUNS
					: step == Step.KNOWN && visibility.isAnyGone() ? PackPainter.CHANGED_LIST : PackPainter.LIST;
			PackPainter.draw(passes, part, layer, view, projection, frustum, renderer, reading, commands, visibility, indices);
		}
	}

	/** @return null if there is nothing to draw */
	private GpuBufferSlice commands(int layer) {
		return renderer.isOut() ? null
				: step == Step.RUNS ? draws[layer]
						: layer < Layer.OPAQUE ? visibility.draws(layer, step != Step.NEW) : visibility.translucentDraws(layer);
	}

	/** One pass with all layers of the group. */
	void pass(ChunkSectionLayerGroup group, GpuTextureView atlas, GpuSampler sampler, GpuTextureView light, boolean wireframe,
			GpuTextureView color, GpuTextureView depth) {
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var corners = indices == 0 ? null : order.getBuffer(indices);
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Terrain " + group.label(), color,
				Optional.empty(), depth, OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("Sampler0", atlas, sampler);
			pass.bindTexture("Sampler2", light, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			for (var layer : group.layers()) {
				render(layer, pass, corners, order.type(), wireframe);
			}
		}
	}

	private void render(ChunkSectionLayer layer, RenderPass pass, GpuBuffer indices, IndexType indexType, boolean wireframe) {
		if (step == Step.PLANNED || step == Step.SAME && wireframe) {
			step = Step.RUNS;
			draws = renderer.listInView(frustum, isNear);
		}
		int index = Layer.of(layer);
		boolean goesOn = far != null && !wireframe;
		if (goesOn && index == Layer.TRANSLUCENT) {
			beyond(FarDraws.Kind.CLEAR, layer, pass);
		}
		if (watch != null && index == 0 && step != Step.NEW) {
			watch.start(pass, step == Step.RUNS);
		}
		boolean listed = step != Step.RUNS && index < Layer.OPAQUE;
		var commands = commands(index);
		if (commands != null) {
			var reading = !listed ? Pipelines.Reading.RUNS
					: step == Step.KNOWN && visibility.isAnyGone() ? Pipelines.Reading.CHANGED_LIST : Pipelines.Reading.LIST;
			int parts = Mood.of(index, Mood.now().parts());
			var pipeline = Pipelines.of(layer, wireframe ? RenderPipelines.WIREFRAME : layer.pipeline(), reading, parts);
			pass.setPipeline(pipeline);
			Mood.now().tell(pass, parts, true);
			pass.setUniform("ChunkSection", transform);
			pass.setUniform(Pipelines.FRAME, frame);
			pass.setUniform(Pipelines.HEADS, memory.get(QuadMemory.HEADS).slice());
			pass.setUniform(Pipelines.QUADS, memory.get(QuadMemory.QUADS).slice());
			pass.setUniform(Pipelines.SHAPES, renderer.shapes().slice());
			if (listed) {
				pass.setUniform(Pipelines.LIST, visibility.list().slice());
				pass.setUniform(Pipelines.BLOCKS, visibility.blocks().slice());
				if (reading == Pipelines.Reading.CHANGED_LIST) {
					pass.setUniform(Pipelines.VISIBLE, visibility.visible().slice());
				}
			} else {
				pass.setVertexBuffer(0, sections.slice());
			}
			pass.setIndexBuffer(indices, indexType);
			draw(pass, commands);
		}
		if (watch != null && index == Layer.OPAQUE - 1 && step != Step.KNOWN) {
			watch.stop(pass);
		}
		if (goesOn && index == Layer.OPAQUE - 1 && step != Step.KNOWN) {
			beyond(FarDraws.Kind.SOLID, ChunkSectionLayer.SOLID, pass);
			beyond(FarDraws.Kind.PLANTS, ChunkSectionLayer.SOLID, pass);
		} else if (goesOn && index == Layer.TRANSLUCENT) {
			beyond(FarDraws.Kind.BORDER, layer, pass);
		}
	}

	private void beyond(FarDraws.Kind kind, ChunkSectionLayer like, RenderPass pass) {
		pass.setUniform("ChunkSection", transform);
		far.paint(kind, pass, like.pipeline());
	}

	static void draw(RenderPass pass, GpuBufferSlice commands) {
		long most = (long) SectionsInView.COMMAND_BYTES * Version.draws(RenderSystem.getDevice());
		for (long from = 0; from < commands.length(); from += most) {
			var part = commands.slice(from, Math.min(most, commands.length() - from));
			pass.drawIndexedIndirect(part, (int) (part.length() / SectionsInView.COMMAND_BYTES));
		}
	}
}
