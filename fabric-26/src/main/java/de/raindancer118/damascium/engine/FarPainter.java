package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.FarDraws.Kind;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws {@link FarTerrain} together with the terrain nearby, in the same passes and with the same depth. That is exact enough for any tile,
 * because it has 32 bits and most of them are for what is far away. See docs/proof/horizon.md, 6.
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

	/** What the shaders call these. */
	private static final String LOOK = "Far";
	private static final String PLACES = "TerrainVertexBuffer";
	private static final String LOOKS = "FarLooks";
	private static final String NEAR = "FarNear";
	private static final String TEXTURES = "FarTextures";
	private static final String ATLAS = "FarAtlas";
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/far");
	private static final VertexFormat PLACE = VertexFormat.builder(1).addAttribute("Place", GpuFormat.RGBA32_SINT).build();
	private static final Map<RenderPipeline, Int2ObjectMap<RenderPipeline>> OURS = new IdentityHashMap<>();

	private static final int PLACES_START = 256;
	/** In steps of the depth. */
	private static final int BEHIND = 4;

	private static FarPainter ready;
	/** Where the last picture came from. */
	private static FarPainter used;
	/** How far the picture has to reach, in blocks. */
	private static float farthest;

	private final FarTerrain terrain = FarTerrain.get();
	private final FrameMemory memory = new FrameMemory("Damascium far draws",
			Game.USAGE_DRAWS | GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_VERTEX);
	private final FarEye sight;
	private final FarDraws draws;
	private GpuBuffer frame;

	public FarPainter() {
		this(FarEye.GAME);
	}

	FarPainter(FarEye sight) {
		this.sight = sight;
		draws = new FarDraws(sight);
	}

	public static boolean isPossible() {
		return Game.NEAR_IS_LARGE && FarTerrain.isPossible() && !Engine.isMissing();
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

	/** @return how far away the last tile may be, in blocks */
	public static float farthest() {
		return farthest;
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
		farthest = reach;
		draws.begin(view, projection, camera);
		lists.list(terrain, Layer.OPAQUE, null);
		draws.add(Kind.SOLID, terrain);
		draws.add(Kind.PLANTS, terrain);
		lists.list(terrain, Layer.CLEAR, draws.frustum());
		draws.add(Kind.CLEAR, terrain);
		try {
			terrain.flush();
			if (!draws.isEmpty()) {
				send(projection);
				ready = this;
			}
		} finally {
			draws.end();
		}
	}

	private void send(Matrix4f projection) {
		frame = memory.next(PLACES_START + draws.bytes());
		try (var mapped = Game.map(frame)) {
			long start = MemoryUtil.memAddress(mapped.data());
			draws.writeLook(start, projection, terrain.near());
			draws.write(start + PLACES_START);
		}
		Version.number(6 * QuadLists.CHUNK);
	}

	/**
	 * Draws in a pass of Minecraft's terrain, for which that has set everything of its own already.
	 *
	 * @param minecrafts what the same layer nearby is drawn with, or would be without {@link Pipelines}
	 */
	void paint(Kind kind, RenderPass pass, RenderPipeline minecrafts) {
		if (draws.length(kind) == 0) {
			return;
		}
		int parts = Mood.ofFar(kind, Mood.now().parts());
		var pipeline = of(kind, minecrafts, parts);
		var compiled = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());
		if (compiled == null) {
			Pipelines.gaveUp(pipeline.getLocation());
			return;
		}
		pass.setPipeline(compiled);
		Mood.now().tell(pass, parts, false);
		pass.setUniform(LOOK, frame.slice(0, FarDraws.LOOK_BYTES));
		pass.setUniform(PLACES, terrain.places().slice());
		pass.setUniform(LOOKS, terrain.looks().slice());
		pass.setUniform(NEAR, terrain.nearTable().slice());
		pass.setUniform(TEXTURES, terrain.textures().slice());
		pass.setUniform(ATLAS, sight.atlas(), RenderSystem.getSamplerCache()
				.getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, true));
		pass.setVertexBuffer(0, frame.slice(PLACES_START, draws.placeBytes()));
		// Minecraft has none as long as nothing nearby is drawn
		var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		pass.setIndexBuffer(order.getBuffer(6 * QuadLists.CHUNK), order.type());
		Terrain.draw(pass, frame.slice(PLACES_START + draws.start(kind), draws.length(kind)));
	}

	/** @return what is drawn together with that layer of the terrain nearby */
	static List<Kind> kinds(ChunkSectionLayer layer, OitStage stage) {
		return switch (layer) {
			case SOLID -> List.of(Kind.SOLID, Kind.PLANTS);
			case CUTOUT -> List.of();
			case TRANSLUCENT -> stage == null ? List.of(Kind.CLEAR, Kind.BORDER) : List.of(Kind.CLEAR);
		};
	}

	/** @param parts of the {@link Mood} */
	static RenderPipeline of(Kind kind, RenderPipeline minecrafts, int parts) {
		int key = parts << 2 | kind.ordinal();
		return OURS.computeIfAbsent(minecrafts, any -> new Int2ObjectOpenHashMap<>()).computeIfAbsent(key, any -> {
			var builder = RenderPipeline.builder(Pipelines.everythingOf(minecrafts))
					.withLocation(Identifier.fromNamespaceAndPath("damascium",
							minecrafts.getLocation().getPath() + "_far_" + kind.name().toLowerCase(Locale.ROOT) + Mood.suffix(parts)))
					.withVertexShader(SHADER).withFragmentShader(SHADER).withVertexBinding(0, PLACE)
					.withBindGroupLayout(Pipelines.missing().withUniform(LOOK, UniformType.UNIFORM_BUFFER)
							.withUniform(LOOKS, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
							.withUniform(NEAR, UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
							.withUniform(TEXTURES, UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_FLOAT)
							.withUniform(ATLAS, UniformType.COMBINED_IMAGE_SAMPLER).build());
			Pipelines.add(builder, parts, false);
			return switch (kind) {
				case SOLID -> builder.build();
				case PLANTS -> builder.withShaderDefine("PLANTS").withCull(false).build();
				case CLEAR -> builder.withShaderDefine("CLEAR").build();
				case BORDER -> builder.withShaderDefine("CLEAR").withShaderDefine("BORDER")
						.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, -1, -BEHIND)).build();
			};
		});
	}
}
