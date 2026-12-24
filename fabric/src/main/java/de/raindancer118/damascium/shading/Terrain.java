package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What the renderer of the terrain gets to know about a pack */
final class Terrain implements TerrainPasses {
	private static final RenderStage[] STAGES = {RenderStage.TERRAIN_SOLID, RenderStage.TERRAIN_CUTOUT_MIPPED, RenderStage.TERRAIN_CUTOUT,
		RenderStage.TERRAIN_TRANSLUCENT, RenderStage.TRIPWIRE};
	private static final List<String> NAMES = List.of("solid", "cutout_mipped", "cutout", "translucent", "tripwire");
	private static final int WATER = 3;
	private static int versions;

	private final Pipeline pipeline;
	private final ProgramVariant[] picture = new ProgramVariant[STAGES.length];
	private final ProgramVariant[] light = new ProgramVariant[STAGES.length];
	/** The programs of the picture without their colors, one for each opaque layer, or null */
	private ProgramVariant[] depth;
	private final int version = ++versions;
	/** Null until somebody asks, because the shaders have to be translated for it */
	private Boolean everything;
	private RenderStage before;
	private ProgramVariant current;
	private boolean restores;
	boolean isShadow;
	/** Whether anything translucent of the terrain may be on the map of the light this time */
	boolean blendsShadow;
	/** Null while nobody can draw the depth before the sky */
	Early early;

	Terrain(Pipeline pipeline) {
		this.pipeline = pipeline;
	}

	static RenderStage stage(RenderType type) {
		return type == RenderType.solid() ? RenderStage.TERRAIN_SOLID
				: type == RenderType.cutoutMipped() ? RenderStage.TERRAIN_CUTOUT_MIPPED
						: type == RenderType.cutout() ? RenderStage.TERRAIN_CUTOUT
								: type == RenderType.tripwire() ? RenderStage.TRIPWIRE : RenderStage.TERRAIN_TRANSLUCENT;
	}

	/** Asks for the programs. Without {@link TerrainPasses#provide} nobody could draw with them. */
	void prepare(boolean shadow) {
		var inputs = Shading.terrainInputs();
		for (int layer = 0; layer < STAGES.length && inputs != null; layer++) {
			boolean water = layer >= WATER;
			if (shadow) {
				light[layer] = variant(water ? ProgramId.SHADOW_WATER : ProgramId.SHADOW_CUTOUT, AlphaTest.CUTOUT, inputs.text(layer, true),
						true);
			} else {
				picture[layer] = variant(water ? ProgramId.WATER : layer == 0 ? ProgramId.TERRAIN_SOLID : ProgramId.TERRAIN_CUTOUT,
						water || layer == 0 ? AlphaTest.OFF : AlphaTest.CUTOUT, inputs.text(layer, false), false);
			}
		}
	}

	/** Once the programs of the picture are translated */
	void prepareDepth() {
		var all = new ProgramVariant[WATER];
		for (int layer = 0; layer < WATER; layer++) {
			var colored = picture[layer];
			var shader = colored == null ? null : colored.handle().shader.depthOnly();
			if (shader == null) {
				return;
			}
			var handle = layer > 1 && colored == picture[layer - 1] ? all[layer - 1].handle()
					: pipeline.programs.add(colored.program().name + " for the depth", () -> shader, List.of(),
							any -> pipeline.units(any, true, true));
			all[layer] = new ProgramVariant(colored.program(), handle, colored.before(), colored.after());
		}
		depth = all;
	}

	/** The programs of the picture that cover what is behind them */
	Stream<ProgramVariant> opaque() {
		return Arrays.stream(picture, 0, WATER);
	}

	/** Which color buffers have nothing left of what was there before wherever one of these programs draws, one bit for each */
	int covered() {
		return opaque().mapToInt(Terrain::covered).reduce(-1, (one, other) -> one & other);
	}

	private static int covered(ProgramVariant variant) {
		var program = variant.program();
		if (program.blend != null && !program.blend.equals(Blend.OFF)
				|| variant.handle().shader.outputs.size() != program.drawBuffers.length) {
			return 0;
		}
		return SkyBehindTerrain.bits(Arrays.stream(program.drawBuffers)
				.filter(buffer -> program.bufferBlends.getOrDefault(buffer, Blend.OFF).equals(Blend.OFF)).toArray());
	}

	/** Whether the depth can be drawn first, and before the sky it is the same as behind it */
	boolean hasSteadyDepth() {
		return depth != null && Stream.of(depth).allMatch(variant -> {
			var linked = variant.handle().linked;
			return !linked.asksForFog && !linked.usesImages && !Pipeline.hasOwnStage(variant.handle().shader)
					&& linked.units.stream().allMatch(TextureUnits::isSteady);
		});
	}

	private ProgramVariant variant(ProgramId id, AlphaTest test, String text, boolean shadow) {
		var program = pipeline.dimension.program(id);
		var inputs = Sources.terrain(text);
		if (!shadow && id != ProgramId.WATER) {
			inputs.depthFirst();
		}
		return program == null ? null : pipeline.draws.variant(program, inputs, test, List.of(), true, true, shadow, text);
	}

	@Override
	public int begin(int layer, Matrix4f view, Matrix4f projection) {
		return begin(isShadow ? light[layer] : picture[layer], layer, view, projection);
	}

	@Override
	public boolean hasDepth() {
		return depth != null;
	}

	@Override
	public int beginDepth(int layer, Matrix4f view, Matrix4f projection) {
		return begin(depth[layer], layer, view, projection);
	}

	@Override
	public boolean wantsEarly() {
		return pipeline.behind.isPossible();
	}

	@Override
	public void setEarly(Early terrain) {
		early = terrain;
	}

	private int begin(ProgramVariant variant, int layer, Matrix4f view, Matrix4f projection) {
		current = Frame.isDrawing() ? variant : null;
		if (current == null) {
			return 0;
		}
		before = VertexMarks.stage;
		VertexMarks.stage(STAGES[layer]);
		var world = pipeline.world;
		world.stage = STAGES[layer];
		world.entity = world.blockEntity = world.item = 0;
		world.drawView = view;
		world.drawProjection = projection;
		if (isShadow) {
			RenderSystem.disableCull();
		}
		pipeline.textures.bindStorages();
		// The terrain works with other framebuffers in between
		ScreenQuad.forgetBinding();
		restores = current.use(pipeline);
		return current.handle().linked.id;
	}

	@Override
	public void end() {
		if (current == null) {
			return;
		}
		if (restores) {
			Blending.restore();
		}
		if (isShadow) {
			RenderSystem.enableCull();
		}
		VertexMarks.stage(before);
		ScreenQuad.forgetBinding();
		current = null;
	}

	@Override
	public int depthTexture() {
		return pipeline.depth();
	}

	@Override
	public int width() {
		return pipeline.width();
	}

	@Override
	public int height() {
		return pipeline.height();
	}

	@Override
	public boolean isShadow() {
		return isShadow;
	}

	@Override
	public float shadowReach() {
		if (!pipeline.usesShadow) {
			return 0;
		}
		var directives = pipeline.directives;
		float ofPack = directives.shadowDistanceRenderMul < 0 ? Float.MAX_VALUE
				: directives.shadowDistance * directives.shadowDistanceRenderMul;
		float nearest = Math.min(ofPack, Shadow.reach());
		return nearest == Float.MAX_VALUE ? -1 : nearest;
	}

	@Override
	public float shadowDepth() {
		// The map moves in steps, by up to one and a half of them along each axis
		return -pipeline.directives.shadowNear - 1.5F * Mth.sqrt(3) * pipeline.directives.shadowIntervalSize;
	}

	@Override
	public boolean everyShadow() {
		if (everything == null) {
			String culling = pipeline.properties.shadowCulling();
			// With an angle of view the light does not come from the same direction everywhere
			everything = "false".equals(culling) || "reversed".equals(culling) || pipeline.directives.shadowFov > 0
					|| Stream.of(light).anyMatch(variant -> variant != null && Pipeline.doesMore(variant.handle().shader));
		}
		return everything;
	}

	@Override
	public void noBlendedShadow() {
		blendsShadow = false;
	}

	@Override
	public Vector3f lightDirection() {
		return pipeline.world.towardsLight();
	}

	@Override
	public int id(BlockState state) {
		return pipeline.names.block(state);
	}

	@Override
	public int layer(BlockState state, int layer) {
		String wish = pipeline.names.layer(state);
		int found = wish == null ? -1 : NAMES.indexOf(wish);
		return found < 0 ? layer : found;
	}

	@Override
	public boolean shadesItself() {
		return !pipeline.properties.flag("oldLighting", false);
	}

	@Override
	public boolean occlusionInAlpha() {
		return pipeline.properties.flag("separateAo", false);
	}

	@Override
	public float occlusion() {
		return pipeline.directives.ambientOcclusionLevel;
	}

	@Override
	public int version() {
		return version;
	}
}
