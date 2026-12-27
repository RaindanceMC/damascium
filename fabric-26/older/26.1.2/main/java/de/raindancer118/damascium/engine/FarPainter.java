package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.FarDraws.Kind;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws {@link FarTerrain} behind the terrain nearby. It has a depth of its own, because the one of Minecraft ends at four times the render
 * distance until 26.2. Where terrain nearby covers it, nothing is drawn. See docs/proof/horizon.md, 6.
 */
public final class FarPainter {
	/** In this order. */
	public enum Layer {
		/** Everything solid, and plants. */
		OPAQUE,
		/** The same without plants, which throw no shadow. */
		SOLID, CLEAR,
		/** The clear ones that may touch terrain nearby. */
		BORDER
	}

	/** Lists what to draw next. */
	public interface Lists {
		/** @param frustum counted from the camera */
		void list(FarTerrain terrain, Layer layer, FrustumIntersection frustum);
	}

	/** Beyond that, 32 bits are enough for a depth of any tile. */
	private static final float NEAR = 4;
	/** Where Minecraft's picture begins. */
	private static final float NEAR_OF_MINECRAFT = 0.05F;
	/** In steps of the depth, which may be off by two where it went from one picture to the other. */
	private static final int BEHIND = 4;

	/** What the shaders call these. */
	private static final String LOOK = "Far";
	private static final String PLACES = "TerrainVertexBuffer";
	private static final String LOOKS = "FarLooks";
	private static final String NEAR_TABLE = "FarNear";
	private static final String TEXTURES = "FarTextures";
	private static final String ATLAS = "FarAtlas";
	private static final String DEPTH = "Depth";
	private static final String DEPTHS = "Depths";
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/far");
	/** Only for its name, see {@link PipelineCopy#SECTION}. */
	private static final VertexFormat PLACE = VertexFormat.builder().add("Place", VertexFormatElement.UV0).build();
	/** By the {@link Kind} and the parts of the {@link Mood}. */
	private static final Int2ObjectMap<RenderPipeline> OURS = new Int2ObjectOpenHashMap<>();
	private static final RenderPipeline BEGIN = depths("begin", true);
	private static final RenderPipeline END = depths("end", false);

	/** Uniform buffers may have to start at such steps. */
	private static final int STEP = 256;
	private static final int PROJECTION_START = STEP;
	private static final int PROJECTION_BYTES = 64;
	private static final int DEPTHS_START = 2 * STEP;
	private static final int DEPTHS_BYTES = 16;
	private static final int PLACES_START = 3 * STEP;

	private static FarPainter ready;
	/** Where the last picture came from. */
	private static FarPainter used;

	private final FarTerrain terrain = FarTerrain.get();
	private final FrameMemory memory = new FrameMemory("Damascium far draws",
			Game.USAGE_DRAWS | GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_VERTEX);
	private final FarDraws draws = new FarDraws(FarEye.GAME);
	private GpuBuffer frame;
	private GpuTexture depth;
	private GpuTextureView depthView;

	public static boolean isPossible() {
		return FarTerrain.isPossible() && !Engine.isMissing();
	}

	/** @return the one that has something to draw in this picture, or null. Only once */
	public static FarPainter takeReady() {
		var painter = ready;
		ready = null;
		used = painter == null ? used : painter;
		return painter;
	}

	/** Everything was drawn and submitted. */
	public static void endFrame() {
		if (used != null) {
			used.memory.endFrame();
		}
	}

	private static RenderPipeline depths(String name, boolean begins) {
		var shader = Identifier.fromNamespaceAndPath("damascium", "core/depths");
		var builder = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("damascium", "far_" + name))
				.withVertexShader(shader).withFragmentShader(shader).withSampler(DEPTH)
				.withVertexFormat(DefaultVertexFormat.EMPTY, PrimitiveTopology.TRIANGLES)
				.withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE))
				.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true)).withCull(false);
		return (begins ? builder.withShaderDefine("BEGIN") : builder.withUniform(DEPTHS, UniformType.UNIFORM_BUFFER)).build();
	}

	/**
	 * All of them, so that Minecraft compiles them while it loads.
	 *
	 * @param mood the parts of the {@link Mood}
	 */
	static List<RenderPipeline> pipelines(int mood) {
		var all = new ArrayList<>(List.of(BEGIN, END));
		for (var kind : Kind.values()) {
			all.add(of(kind, Mood.ofFar(kind, mood)));
		}
		return all;
	}

	private static RenderPipeline of(Kind kind, int parts) {
		return OURS.computeIfAbsent(parts << 2 | kind.ordinal(), any -> {
			var minecrafts = (kind == Kind.SOLID || kind == Kind.PLANTS ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT)
					.pipeline();
			var builder = PipelineCopy.from(minecrafts)
					.withLocation(Identifier.fromNamespaceAndPath("damascium",
							minecrafts.getLocation().getPath() + "_far_" + kind.name().toLowerCase(Locale.ROOT) + Mood.suffix(parts)))
					.withVertexShader(SHADER).withFragmentShader(SHADER).withVertexFormat(PLACE, PrimitiveTopology.TRIANGLES)
					.withUniform(LOOK, UniformType.UNIFORM_BUFFER).withSampler(ATLAS)
					.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true));
			Pipelines.add(builder, parts, false);
			Pipelines.reading(builder, List.of(PLACES, LOOKS, NEAR_TABLE, TEXTURES));
			return switch (kind) {
				case SOLID -> builder.build();
				case PLANTS -> builder.withShaderDefine("PLANTS").withCull(false).build();
				case CLEAR -> builder.withShaderDefine("CLEAR").build();
				case BORDER -> builder.withShaderDefine("CLEAR").withShaderDefine("BORDER")
						.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true, 1, BEHIND)).build();
			};
		});
	}

	/**
	 * Before {@link #draw}, which sends it together with the rest. It gets drawn after the water nearby and closes the gaps between that
	 * and the water behind it. See docs/proof/horizon.md, 4.
	 */
	public void drawBorder(Lists lists, Matrix4f view, Matrix4f projection, Vec3 camera) {
		draws.begin(view, projection, camera);
		lists.list(terrain, Layer.BORDER, draws.frustum());
		draws.add(Kind.BORDER, terrain);
	}

	/**
	 * Finds out what to draw and sends it to the graphics card, before the first pass.
	 *
	 * @param reach how many blocks away the last tile may be
	 */
	public void draw(Lists lists, Matrix4f view, Matrix4f projection, Vec3 camera, float reach) {
		var change = change(Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState.depthFar, reach);
		var farther = stretched(projection, change);
		draws.begin(view, projection, camera);
		// What is beyond the end of Minecraft's picture is in ours
		draws.frustum().set(new Matrix4f(farther).mul(view), false);
		lists.list(terrain, Layer.OPAQUE, null);
		draws.add(Kind.SOLID, terrain);
		draws.add(Kind.PLANTS, terrain);
		lists.list(terrain, Layer.CLEAR, draws.frustum());
		draws.add(Kind.CLEAR, terrain);
		try {
			terrain.flush();
			if (!draws.isEmpty()) {
				send(projection, farther, change);
				ready = this;
			}
		} finally {
			draws.end();
		}
	}

	private void send(Matrix4f projection, Matrix4f farther, Vector2f change) {
		frame = memory.next(PLACES_START + draws.bytes());
		try (var mapped = Game.map(frame)) {
			long start = MemoryUtil.memAddress(mapped.data());
			draws.writeLook(start, projection, terrain.near());
			farther.getToAddress(start + PROJECTION_START);
			// Back from what the graphics card has made of it, 0 to 1
			MemoryUtil.memPutFloat(start + DEPTHS_START, 0.5F / change.x);
			MemoryUtil.memPutFloat(start + DEPTHS_START + 4, 0.5F - 0.5F * change.y / change.x);
			draws.write(start + PLACES_START);
		}
		Version.number(6 * QuadLists.CHUNK);
	}

	/**
	 * What the third row of a projection has to become so that its picture begins and ends elsewhere. That row and the last one of
	 * Minecraft are mixed, whatever else moves the camera.
	 *
	 * @return how much of the third row and how much of the last one
	 */
	static Vector2f change(float far, float reach) {
		float scale = (far + NEAR_OF_MINECRAFT) / (NEAR_OF_MINECRAFT - far);
		float shift = 2 * far * NEAR_OF_MINECRAFT / (NEAR_OF_MINECRAFT - far);
		float newScale = (reach + NEAR) / (NEAR - reach);
		float newShift = 2 * reach * NEAR / (NEAR - reach);
		float part = newShift / shift;
		return new Vector2f(part, part * scale - newScale);
	}

	static Matrix4f stretched(Matrix4f projection, Vector2f change) {
		var third = projection.getRow(2, new Vector4f()).mul(change.x);
		var last = projection.getRow(3, new Vector4f()).mul(change.y);
		return new Matrix4f(projection).setRow(2, third.add(last));
	}

	/**
	 * After the opaque terrain nearby is drawn.
	 *
	 * @param transform what Minecraft's shaders need to know about the view
	 */
	void paintBehind(GpuBufferSlice transform, GpuTextureView light, GpuTextureView color, GpuTextureView minecrafts) {
		if (draws.length(Kind.SOLID) + draws.length(Kind.PLANTS) + draws.length(Kind.CLEAR) == 0) {
			return;
		}
		fit(minecrafts.getWidth(0), minecrafts.getHeight(0));
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		var exact = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (var pass = encoder.createRenderPass(() -> "Damascium far terrain", color, OptionalInt.empty(), depthView,
				OptionalDouble.of(1))) {
			pass.setPipeline(BEGIN);
			pass.bindTexture(DEPTH, minecrafts, exact);
			pass.draw(0, 3);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("Projection", frame.slice(PROJECTION_START, PROJECTION_BYTES));
			pass.setUniform("ChunkSection", transform);
			pass.bindTexture("Sampler2", light, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			paint(Kind.SOLID, pass);
			paint(Kind.PLANTS, pass);
			paint(Kind.CLEAR, pass);
		}
		try (var pass = encoder.createRenderPass(() -> "Damascium depth of far terrain", color, OptionalInt.empty(), minecrafts,
				OptionalDouble.empty())) {
			pass.setPipeline(END);
			pass.bindTexture(DEPTH, depthView, exact);
			pass.setUniform(DEPTHS, frame.slice(DEPTHS_START, DEPTHS_BYTES));
			pass.draw(0, 3);
		}
	}

	/** In the pass with the clear terrain nearby, after that. Its uniforms have to be set. */
	void paintBorder(RenderPass pass) {
		paint(Kind.BORDER, pass);
	}

	private void fit(int width, int height) {
		if (depth != null && depth.getWidth(0) == width && depth.getHeight(0) == height) {
			return;
		}
		if (depth != null) {
			depthView.close();
			depth.close();
		}
		var device = RenderSystem.getDevice();
		depth = device.createTexture(() -> "Damascium far depth", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
				GpuFormat.DEPTH32, width, height, 1, 1);
		depthView = device.createTextureView(depth);
	}

	private void paint(Kind kind, RenderPass pass) {
		if (draws.length(kind) == 0) {
			return;
		}
		int parts = Mood.ofFar(kind, Mood.now().parts());
		var pipeline = of(kind, parts);
		var uniforms = DirectDraws.uniforms(pipeline);
		if (uniforms == null) {
			Pipelines.gaveUp(pipeline.getLocation());
			return;
		}
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		var indices = order.getBuffer(6 * QuadLists.CHUNK);
		var pictures = FarEye.GAME.atlas();
		pass.setPipeline(pipeline);
		Mood.now().tell(pass, parts, false);
		pass.setUniform(LOOK, frame.slice(0, FarDraws.LOOK_BYTES));
		pass.setUniform(PLACES, terrain.places());
		pass.setUniform(LOOKS, terrain.looks());
		pass.setUniform(NEAR_TABLE, terrain.nearTable());
		pass.setUniform(TEXTURES, terrain.textures());
		pass.bindTexture("Sampler0", pictures, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		pass.bindTexture(ATLAS, pictures, RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
				FilterMode.NEAREST, FilterMode.NEAREST, true));
		pass.setIndexBuffer(indices, order.type());
		DirectDraws.prepare(pass, frame);
		DirectDraws.widen(uniforms.get(PLACES), GL30C.GL_RGBA32UI, terrain.places());
		DirectDraws.widen(uniforms.get(LOOKS), GL30C.GL_R32UI, terrain.looks());
		DirectDraws.widen(uniforms.get(NEAR_TABLE), GL30C.GL_R32UI, terrain.nearTable());
		DirectDraws.widen(uniforms.get(TEXTURES), GL30C.GL_RGBA32F, terrain.textures());
		DirectDraws.draw(frame, PLACES_START, frame.slice(PLACES_START + draws.start(kind), draws.length(kind)), indices, order.type());
	}
}
