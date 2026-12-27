package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.Pictures;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * What the renderer of the terrain gets to know about a pack: the programs of its layers, for the picture and for the shadow, and the
 * answers to the questions of {@link TerrainPasses}.
 */
final class Terrain implements TerrainPasses {
	/** By layer, in the order of engine.Layer. */
	private static final RenderStage[] STAGES = {RenderStage.TERRAIN_SOLID, RenderStage.TERRAIN_CUTOUT_MIPPED, RenderStage.TERRAIN_CUTOUT,
		RenderStage.TERRAIN_TRANSLUCENT, RenderStage.TRIPWIRE};
	private static final List<String> NAMES = List.of("solid", "cutout_mipped", "cutout", "translucent", "tripwire");
	private static final int SOLID = 0;
	/** The first translucent layer, all before it are opaque. */
	private static final int TRANSLUCENT = 3;
	/** The map moves in steps, by up to one and a half of them along each axis. This is how many that are along its diagonal. */
	private static final float MOST_STEPS = 1.5F * Mth.sqrt(3);

	private final Pipeline pipeline;
	/** Asked for every side of a block, so nobody looks them up by name again. */
	private final boolean shadesItself;
	private final boolean occlusionInAlpha;
	private final String shadowCulling;
	/** What is drawn into between the depth and the colors. Far terrain gets its own in between. */
	private final Predicate<String> changing;
	/** The programs by layer, null for a layer that is not drawn. */
	private final ProgramVariant[] ofPicture = new ProgramVariant[STAGES.length];
	private final ProgramVariant[] ofShadow = new ProgramVariant[STAGES.length];
	/** The programs of the picture without their colors, one for each opaque layer, or null. */
	private ProgramVariant[] ofDepth;
	/** Whether everything has to be on the map of the light. Null until somebody asks, because the shaders have to be translated for it. */
	private Boolean needsEverything;
	/** Null until somebody asks, too. */
	private Boolean reshapes;
	/** The program between {@link #begin} and {@link #end}, and what has to be put back behind it. */
	private ProgramVariant current;
	private RenderStage stageBefore;
	private boolean restoresBlending;
	/** Whether the map of the light is being drawn right now. */
	boolean isShadow;
	/** Whether anything translucent of the terrain may be on the map of the light this time. */
	boolean blendsShadow;
	/** Null while nobody can draw the depth before the sky. */
	Early early;

	Terrain(Pipeline pipeline) {
		this.pipeline = pipeline;
		boolean isKnown = pipeline.dimension.knowsTerrain();
		shadesItself = isKnown && !pipeline.properties.flag("oldLighting", false);
		occlusionInAlpha = isKnown && pipeline.properties.flag("separateAo", false);
		shadowCulling = pipeline.properties.shadowCulling();
		var dimension = pipeline.dimension;
		changing = Pictures.changedBy(Pictures.ANY_DEPTH,
				Stream.of(dimension.terrain(ProgramId.TERRAIN_SOLID), dimension.terrain(ProgramId.TERRAIN_CUTOUT),
						dimension.program(ProgramId.DH_TERRAIN), dimension.program(ProgramId.DH_GENERIC)));
	}

	static RenderStage stage(RenderType type) {
		if (type == RenderType.solid()) {
			return RenderStage.TERRAIN_SOLID;
		}
		if (type == RenderType.cutoutMipped()) {
			return RenderStage.TERRAIN_CUTOUT_MIPPED;
		}
		if (type == RenderType.cutout()) {
			return RenderStage.TERRAIN_CUTOUT;
		}
		return type == RenderType.tripwire() ? RenderStage.TRIPWIRE : RenderStage.TERRAIN_TRANSLUCENT;
	}

	/** Asks for the programs. Without {@link TerrainPasses#provide} nobody could draw with them. */
	void prepare(boolean shadow) {
		var inputs = Shading.terrainInputs();
		if (inputs == null) {
			return;
		}
		for (int layer = 0; layer < STAGES.length; layer++) {
			var text = inputs.text(layer, shadow);
			if (shadow) {
				ofShadow[layer] = variant(layer < TRANSLUCENT ? ProgramId.SHADOW_CUTOUT : ProgramId.SHADOW_WATER, AlphaTest.CUTOUT, text,
						true);
			} else if (layer == SOLID) {
				ofPicture[layer] = variant(ProgramId.TERRAIN_SOLID, AlphaTest.OFF, text, false);
			} else if (layer < TRANSLUCENT) {
				ofPicture[layer] = variant(ProgramId.TERRAIN_CUTOUT, AlphaTest.CUTOUT, text, false);
			} else {
				ofPicture[layer] = variant(ProgramId.WATER, AlphaTest.OFF, text, false);
			}
		}
	}

	/** Once the programs of the picture are translated. */
	void prepareDepth() {
		var all = new ProgramVariant[TRANSLUCENT];
		for (int layer = 0; layer < TRANSLUCENT; layer++) {
			var colored = ofPicture[layer];
			var shader = colored == null ? null : colored.handle().shader.depthOnly();
			if (shader == null) {
				return;
			}
			// Both cutout layers share a program as long as their inputs are the same
			boolean isSameAsBefore = layer > 1 && colored == ofPicture[layer - 1];
			var handle = isSameAsBefore ? all[layer - 1].handle()
					: pipeline.programs.add(colored.program().name + " for the depth", () -> shader, List.of(),
							any -> pipeline.samplerUnits.ofWorld(any, true, true));
			all[layer] = new ProgramVariant(colored.program(), handle, colored.before(), colored.after());
		}
		ofDepth = all;
	}

	/** The programs of the picture that cover what is behind them. */
	Stream<ProgramVariant> opaque() {
		return Arrays.stream(ofPicture, 0, TRANSLUCENT);
	}

	/** Which color buffers have nothing left of what was there before wherever one of these programs draws, one bit for each. */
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

	/** Whether the depth can be drawn first, and before the sky it is the same as behind it. */
	boolean hasSteadyDepth() {
		return ofDepth != null && Stream.of(ofDepth).allMatch(variant -> {
			var linked = variant.handle().linked;
			return !linked.asksForFog && !linked.usesImages && !Pipeline.hasOwnStage(variant.handle().shader)
					&& linked.units.stream().allMatch(TextureUnits::isSteady);
		});
	}

	private ProgramVariant variant(ProgramId id, AlphaTest test, String text, boolean shadow) {
		var program = pipeline.dimension.terrain(id);
		var inputs = Sources.terrain(text);
		if (!shadow && id != ProgramId.WATER) {
			inputs.depthFirst().changing(changing);
		}
		return pipeline.draws.variant(program, inputs, test, List.of(), true, true, shadow, text);
	}

	@Override
	public int begin(int layer, Matrix4f view, Matrix4f projection) {
		return begin(isShadow ? ofShadow[layer] : ofPicture[layer], layer, view, projection);
	}

	@Override
	public boolean hasDepth() {
		return ofDepth != null;
	}

	@Override
	public int beginDepth(int layer, Matrix4f view, Matrix4f projection) {
		return begin(ofDepth[layer], layer, view, projection);
	}

	@Override
	public boolean wantsEarly() {
		return pipeline.skyBehindTerrain.isPossible();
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
		stageBefore = VertexMarks.stage;
		VertexMarks.stage(STAGES[layer]);
		var draw = pipeline.world.draw;
		draw.reset(STAGES[layer]);
		draw.view = view;
		draw.projection = projection;
		if (isShadow) {
			RenderSystem.disableCull();
		}
		pipeline.textures.bindStorages();
		pipeline.bindSurfaceMaps(Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).id);
		// The terrain works with other framebuffers in between
		ScreenQuad.forgetBinding();
		restoresBlending = current.use(pipeline);
		return current.handle().linked.id;
	}

	@Override
	public void end() {
		if (current == null) {
			return;
		}
		if (restoresBlending) {
			Blending.restore();
		}
		if (isShadow) {
			RenderSystem.enableCull();
		}
		VertexMarks.stage(stageBefore);
		ScreenQuad.forgetBinding();
		current = null;
	}

	@Override
	public int depthTexture() {
		return pipeline.depth();
	}

	@Override
	public Vector2f shift() {
		return pipeline.shift();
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
	public boolean drawsHorizon() {
		return pipeline.world.distance.drawsHorizon();
	}

	@Override
	public boolean takesHorizonForNear() {
		return pipeline.world.distance.takesHorizonForNear();
	}

	@Override
	public boolean fillsRing(double begin, double end, double sea) {
		return pipeline.distant.fillsRing(begin, end, sea);
	}

	@Override
	public int depthBehind() {
		return pipeline.distant.depthBehind();
	}

	@Override
	public boolean reshapes() {
		if (reshapes == null) {
			reshapes = Stream.of(ofPicture).anyMatch(variant -> variant != null && variant.handle().shader.reshapes());
		}
		return reshapes;
	}

	@Override
	public float shadowDepth() {
		return -pipeline.directives.shadowNear - MOST_STEPS * pipeline.directives.shadowIntervalSize;
	}

	@Override
	public boolean everyShadow() {
		if (needsEverything == null) {
			// With an angle of view the light does not come from the same direction everywhere
			needsEverything = "false".equals(shadowCulling) || pipeline.directives.shadowFov > 0
					|| !hasCloseReach()
							&& Stream.of(ofShadow).anyMatch(variant -> variant != null && Pipeline.doesMore(variant.handle().shader));
		}
		return needsEverything;
	}

	@Override
	public float closeReach() {
		return hasCloseReach() ? pipeline.directives.voxelDistance : 0;
	}

	/** Packs that make voxels of what is around the player, and shadows of the rest. */
	private boolean hasCloseReach() {
		return "reversed".equals(shadowCulling);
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
		return pipeline.packIds.block(state);
	}

	@Override
	public int layer(BlockState state, int layer) {
		String wish = pipeline.packIds.layer(state);
		int found = wish == null ? -1 : NAMES.indexOf(wish);
		return found < 0 ? layer : found;
	}

	@Override
	public boolean shadesItself() {
		return shadesItself;
	}

	@Override
	public boolean occlusionInAlpha() {
		return occlusionInAlpha;
	}

	@Override
	public float occlusion() {
		return pipeline.directives.ambientOcclusionLevel;
	}

	@Override
	public boolean needsMeshesOf(TerrainPasses other) {
		return other instanceof Terrain before && shadesItself == before.shadesItself && occlusionInAlpha == before.occlusionInAlpha
				&& occlusion() == before.occlusion() && everyShadow() == before.everyShadow()
				&& pipeline.packIds.isSameForBlocks(before.pipeline.packIds);
	}
}
