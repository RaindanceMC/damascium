package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shading.TerrainPasses;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

/** Draws terrain with the programs of a shader pack, and tells these where its corners are. */
final class PackPainter {
	/** Depth and colors in one go, or first the depth of everything and then the colors of what is in front. */
	enum Part {
		ALL, DEPTH, COLORS
	}

	/** How the shader finds the quads of a draw, see pack.glsl. */
	static final int RUNS = 0;
	static final int LIST = 1;
	static final int CHANGED_LIST = 2;

	/** Storage buffers, in the order of pack.glsl. */
	private static final int BUFFERS = 7;
	private static final int LIST_BINDING = TerrainPasses.FIRST_STORAGE + 5;
	/** Packs know a third opaque layer. */
	private static final int LEFT_OUT = 1;

	/**
	 * Packs let plants and water wave. These are the most that common ones do, in blocks, and how much a face may turn. For graphics cards
	 * without {@link CornerFeedback}.
	 */
	private static final SectionsInView.Movement WAVES = new SectionsInView.Movement() {
		@Override
		public float reach(int layer) {
			return layer == Layer.SOLID ? 0.0625F : 0.75F;
		}

		@Override
		public float tilt(int layer) {
			return layer == Layer.SOLID ? 0.03F : 1;
		}

		@Override
		public float turnsWithin() {
			return Float.MAX_VALUE;
		}
	};

	private static Boolean isPossible;
	/** Whether the graphics card says which quads can be seen, null until somebody has asked it. */
	private static Boolean isListed;
	/** Whether the corners tell how far they were moved, null until somebody has asked the graphics card. */
	private static Boolean isTold;
	private static CornerFeedback feedback;
	private static final Map<Integer, Program> PROGRAMS = new HashMap<>();
	private static TerrainPasses drawnWith;
	/** Whether to draw the depth first, without and with {@link Terrain.Step#RUNS}. Two questions at once would answer each other. */
	static final Trial[] TRIALS = new Trial[2];
	private static final PackStopwatch[] STOPWATCHES = {new PackStopwatch((second, nanos) -> TRIALS[0].took(second, nanos)),
		new PackStopwatch((second, nanos) -> TRIALS[1].took(second, nanos))};

	static {
		TerrainPasses.provide(PackPainter::inputs);
	}

	private PackPainter() {}

	/**
	 * Loads the class. From then on packs know what their programs get from Damascium. On the thread that draws, the others that read packs
	 * may not ask the graphics card.
	 */
	static void introduce() {
		if (isListed == null && PackSource.isPossible()) {
			isListed = Visibility.isPossible(ComputeDevice.forPacks(RenderSystem.getDevice()));
			isTold = CornerFeedback.isPossible(BUFFERS);
		}
	}

	/** Packs read the terrain in the vertex shader and get the lower storage bindings for themselves. */
	static boolean isPossible() {
		// Asked every frame, and the driver would finish everything that is still queued before each answer
		if (isPossible == null) {
			isPossible = GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= BUFFERS
					&& GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) >= TerrainPasses.FIRST_STORAGE + BUFFERS;
		}
		return isPossible;
	}

	/** @return what goes in front of the vertex shader of a pack for a layer */
	static String inputs(int layer, boolean isShadow) {
		String places = Boolean.TRUE.equals(isListed) ? "" : "#define DAMASCIUM_PLACED\n";
		return places + told() + (isShadow ? "#define DAMASCIUM_SHADOW\n" : "") + ShaderTexts.whole("pack.glsl");
	}

	/** @return the line that lets corners tell how far they were moved, if the graphics card can do that */
	static String told() {
		return Boolean.TRUE.equals(isTold) ? "#define DAMASCIUM_FEEDBACK\n" : "";
	}

	static int layerOfPack(int layer) {
		return layer < Layer.OPAQUE ? layer : layer + LEFT_OUT;
	}

	static int layerOfOurs(int layer) {
		return layer < Layer.OPAQUE ? layer : Math.max(Layer.CUTOUT, Math.min(layer - LEFT_OUT, Layer.COUNT - 1));
	}

	/** The opaque layers of one picture, in whichever way is faster. See docs/PROOF.md, lemma 10. */
	static final class Opaque {
		private final TerrainPasses passes;
		private final ComputeRenderer renderer;
		private final Terrain terrain;
		private final Matrix4f view;
		private final Matrix4f projection;
		private final GpuTextureView depth;
		private boolean isChosen;
		private boolean isDepthFirst;
		private boolean isDepthThere;
		/** Which of the {@link #TRIALS} it belongs to. */
		private int way;

		/** @param depth what the pack draws them into */
		Opaque(TerrainPasses passes, ComputeRenderer renderer, Terrain terrain, Matrix4f view, Matrix4f projection, GpuTextureView depth) {
			this.passes = passes;
			this.renderer = renderer;
			this.terrain = terrain;
			this.view = view;
			this.projection = projection;
			this.depth = depth;
		}

		/**
		 * Before the sky, for packs that leave it out behind the terrain.
		 * @return whether the depth of all opaque terrain is there now, {@link #draw} only adds the colors then
		 */
		boolean drawDepth() {
			choose();
			if (isDepthFirst) {
				find(Part.DEPTH);
				isDepthThere = true;
			}
			return isDepthThere;
		}

		void draw() {
			if (!isChosen) {
				choose();
			}
			if (!isDepthThere) {
				find(isDepthFirst ? Part.DEPTH : Part.ALL);
			}
			if (isDepthFirst) {
				terrain.showAll();
				drawLayers(Part.COLORS);
			}
			STOPWATCHES[way].stop();
			renderer.stopTime();
			if (feedback != null) {
				feedback.update();
			}
		}

		private void choose() {
			isChosen = true;
			know(passes);
			way = terrain.step() == Terrain.Step.RUNS ? 1 : 0;
			renderer.startTime(way == 1);
			var trial = TRIALS[way];
			trial.look(view);
			isDepthFirst = passes.hasDepth() && trial.second();
			if (passes.hasDepth() && trial.wantsTime()) {
				STOPWATCHES[way].start(isDepthFirst);
			}
		}

		/** Draws what the last picture found, then finds out what else can be seen and draws that. */
		private void find(Part part) {
			if (passes.drawsHorizon()) {
				FarTerrain.get().edge.raise(renderer.drawTable, renderer.opaque, passes.depthTexture(), passes.width(), passes.height(),
						view,
						projection, renderer.frustum.camera);
			}
			boolean isNewNext = terrain.start(false);
			drawLayers(part);
			if (isNewNext) {
				terrain.look(depth);
				drawLayers(part);
			}
			if (passes.drawsHorizon()) {
				FarTerrain.get().edge.lower(passes.depthBehind());
			}
		}

		private void drawLayers(Part part) {
			for (int layer = 0; layer < Layer.OPAQUE; layer++) {
				terrain.drawWith(passes, part, layer, view, projection);
			}
		}
	}

	/** Before anything is drawn with another pack than the last time. */
	static void know(TerrainPasses passes) {
		if (drawnWith != passes) {
			// The numbers of the old programs may already belong to those of another pack
			PROGRAMS.clear();
			TRIALS[0] = new Trial();
			TRIALS[1] = new Trial();
			drawnWith = passes;
			if (Boolean.TRUE.equals(isTold)) {
				if (feedback == null) {
					feedback = new CornerFeedback();
				}
				feedback.restart(passes.reshapes());
			}
		}
	}

	/**
	 * Draws one layer into what the pack has for it. No render pass may be open.
	 *
	 * @param reading one of {@link #RUNS}, {@link #LIST} and {@link #CHANGED_LIST}
	 * @param commands the draws for it
	 * @param visibility null for {@link #RUNS}
	 */
	static void draw(TerrainPasses passes, Part part, int layer, Matrix4f view, Matrix4f projection, ViewFrustum frustum,
			ComputeRenderer renderer, int reading, GpuBufferSlice commands, Visibility visibility, int indices) {
		know(passes);
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var corners = order.getBuffer(indices);
		setUp(layer);
		int packs = layerOfPack(layer);
		int id = part == Part.DEPTH ? passes.beginDepth(packs, view, projection) : passes.begin(packs, view, projection);
		if (part == Part.DEPTH) {
			GlState._colorMask(0);
		} else if (part == Part.COLORS) {
			GlState._depthMask(false);
			GlState._depthFunc(GL11C.GL_EQUAL);
		}
		if (id != 0) {
			var program = PROGRAMS.computeIfAbsent(id, Program::of);
			describe(program, passes, frustum);
			program.set("damascium_Reading", reading);
			bind(renderer);
			if (feedback != null && !passes.isShadow()) {
				var straight = shifted(projection, passes.shift());
				float perBlock = PackSource.shiftPerBlock(straight, passes.width(), passes.height());
				feedback.ask(program, layer, new Matrix4f(straight).mul(view), perBlock);
			}
			if (reading != RUNS) {
				bind(LIST_BINDING, visibility.list());
				bind(LIST_BINDING + 1, visibility.visible());
			}
			DirectDraws.draw(renderer.sections, 0, commands, corners, order.type());
			GlState._glBindVertexArray(0);
		}
		passes.end();
		tidy(layer);
	}

	/** @return how far corners may be from where the meshes have them with this pack */
	static SectionsInView.Movement movement(TerrainPasses passes) {
		know(passes);
		return feedback != null ? feedback : WAVES;
	}

	/** @param shift null if nobody knows it */
	static Matrix4f shifted(Matrix4f projection, Vector2f shift) {
		return shift == null ? projection : new Matrix4f(projection).translateLocal(shift.x, shift.y, 0);
	}

	private static void describe(Program program, TerrainPasses passes, ViewFrustum frustum) {
		var camera = frustum.camera;
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set("damascium_CameraBlock", x, y, z);
		program.set("damascium_CameraOffset", (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
		program.set("damascium_ShadeApart", passes.occlusionInAlpha() ? 1 : 0);
	}

	private static void bind(ComputeRenderer renderer) {
		int binding = TerrainPasses.FIRST_STORAGE;
		bind(binding, renderer.memory.get(QuadMemory.HEADS));
		bind(binding + 1, renderer.memory.get(QuadMemory.QUADS));
		bind(binding + 2, renderer.shapes());
		bind(binding + 3, renderer.memory.get(QuadMemory.MARKS));
		var places = renderer.memory.get(QuadMemory.PLACES);
		if (places != null) {
			bind(binding + 4, places);
		}
	}

	private static void bind(int binding, GpuBuffer buffer) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, DirectDraws.handle(buffer));
	}

	/** What Minecraft's own pipelines for the layers ask for. The pack may change how things are mixed after that. */
	private static void setUp(int layer) {
		GlState._enableDepthTest();
		GlState._depthFunc(GL11C.GL_LEQUAL);
		GlState._depthMask(true);
		GlState._disablePolygonOffset();
		GlState._disableScissorTest();
		GlState._enableCull();
		GlState._polygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
		GlState._colorMask(15);
		if (layer < Layer.OPAQUE) {
			GlState._disableBlend(0);
			GL11C.glDisable(GL11C.GL_BLEND);
		} else {
			GlState._enableBlend(0);
			// For all textures of the pack
			GL11C.glEnable(GL11C.GL_BLEND);
			GlState._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE, GL14C.GL_ONE_MINUS_SRC_ALPHA);
		}
	}

	private static void tidy(int layer) {
		GlState._colorMask(15);
		GlState._depthMask(true);
		GlState._depthFunc(GL11C.GL_LEQUAL);
		if (layer >= Layer.OPAQUE) {
			GlState._disableBlend(0);
		}
	}
}
