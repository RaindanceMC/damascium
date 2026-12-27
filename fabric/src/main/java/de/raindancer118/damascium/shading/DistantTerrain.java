package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FarLight;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.engine.FarTextures;
import de.raindancer118.damascium.engine.RingCheck;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Pictures;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.TextureFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The programs and the depth that a pack has for the terrain of Distant Horizons. {@link DistantHorizons} draws with them. Packs that have
 * none draw our own far terrain with those for the terrain nearby, see docs/proof/horizon.md, 10.
 *
 * <p>Which program draws what, into which textures and when the depth is copied is the way of Iris (DHCompatInternal, IrisLodRenderProgram,
 * LodRendererEvents, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class DistantTerrain {
	/** One of the programs, with its uniforms that change from draw to draw. */
	static final class Part {
		final ProgramVariant variant;
		private final List<String> uniforms;
		/** By the order of {@link #uniforms}, null until somebody asks. */
		private int[] locations;

		private Part(ProgramVariant variant, List<String> uniforms) {
			this.variant = variant;
			this.uniforms = uniforms;
		}

		int id() {
			return variant.handle().linked.id;
		}

		/** @param uniform its place in the list of {@link #OFFSET}, {@link #OPAQUE}, {@link #SHARED} or {@link #GROUP} */
		int location(int uniform) {
			if (locations == null) {
				locations = uniforms.stream().mapToInt(name -> glGetUniformLocation(id(), name)).toArray();
			}
			return locations[uniform];
		}
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final float[] FARTHEST = {1};
	/** What OpenGL 4.3 promises for a fragment shader. */
	private static final int MOST_BUFFERS = 8;
	private static final List<String> OFFSET = List.of("iris_ModelOffset");
	private static final List<String> OPAQUE = List.of("iris_ModelOffset", "iris_IsNearDrawn");
	private static final int IS_NEAR_DRAWN = 1;
	private static final List<String> SHARED = List.of("iris_ModelOffset", "damascium_Ring");
	private static final int RING = 1;
	/** Behind the names of programs that are for something else as well. */
	private static final String FOR_FAR = " for far terrain";
	/** In the order of {@link DistantHorizons}. */
	private static final List<String> GROUP = List.of("iris_GroupChunk", "iris_GroupInChunk", "iris_CameraChunk", "iris_CameraInChunk",
			"iris_BoxLight");

	/** {@link FarTerrain} finds the corners without any. */
	private static final List<String> ATTRIBUTES = FarTerrain.isPossible() ? List.of() : DistantInputs.TERRAIN;

	final Pipeline pipeline;
	/** Whether the programs are those for the terrain nearby, because the pack has no others. */
	private final boolean areForNear;
	/** All of these are null if nothing of it is visible with the pack. */
	final Part terrain;
	/** Null as well if the pack makes other faces out of what it gets, or if they come from Distant Horizons, which has no plants. */
	final Part plants;
	/** Without colors, both null if the pack does more with a pixel than to color it. */
	Part terrainDepth;
	Part plantsDepth;
	/** Without faces, both null if the pack needs to know more about them than {@link #marks} says. */
	Part terrainPixels;
	Part plantsPixels;
	/** Which face is in front in each pixel. Written by the programs for the depth, null without {@link #terrainPixels}. */
	private Buffers marks;
	final Part water;
	final Part boxes;
	/** Null if far terrain throws no shadow. */
	Part shadow;
	/** Null if the one above draws water as well. */
	private Part shadowOfWater;
	/** With water and without, the first one is drawn into. With programs for the terrain nearby the second one is {@link #joined}. */
	private final int[] depths = new int[2];
	/** This and the next one are null if the pack has programs for far terrain. */
	private final JoinedDepth joined;
	private final PlainTexture plain;
	/** Null if the pack does not know that there is far terrain, then it cannot leave out any. */
	private final RingCheck ring;
	/** Holds nothing but the depth that is drawn into. */
	private int clearing;
	/** Whether anything was drawn into the depth since it was cleared. */
	private boolean isDirty;
	private boolean restoresBlending;

	DistantTerrain(Pipeline pipeline) {
		this.pipeline = pipeline;
		boolean isKnown = pipeline.dimension.program(ProgramId.DH_TERRAIN) != null;
		areForNear = !pipeline.knowsDistant && Distance.isDrawn() && Distance.isOwn() && FarTerrain.isPossible();
		joined = areForNear ? new JoinedDepth(pipeline) : null;
		plain = areForNear ? new PlainTexture() : null;
		ring = areForNear ? null : new RingCheck();
		if (areForNear) {
			var changing = Pictures.changedBy(Pictures.ANY_DEPTH,
					Stream.of(ProgramId.TERRAIN_SOLID, ProgramId.TERRAIN_CUTOUT).map(pipeline.dimension::terrain));
			terrain = near(ProgramId.TERRAIN_SOLID, DistantInputs.nearby(corners(true, false), false).changing(changing));
			plants = near(ProgramId.TERRAIN_CUTOUT, DistantInputs.nearby(corners(true, true), true).changing(changing));
			var ofWater = pipeline.dimension.terrain(ProgramId.WATER);
			water = part(ofWater, ofWater.name + FOR_FAR,
					DistantInputs.waterNearby(Sources.lines(FarTerrain.sharedInputs()), isBlended(ofWater)), ATTRIBUTES,
					SHARED,
					() -> depths[1]);
			boxes = null;
			return;
		}
		boolean draws = Distance.isDrawn() && isKnown;
		var changing = Pictures.changedBy(Pictures.FAR_DEPTH, Stream.of(pipeline.dimension.program(ProgramId.DH_TERRAIN)));
		terrain = draws
				? part(ProgramId.DH_TERRAIN, DistantInputs.opaqueTerrain(corners(true, false)).changing(changing), ATTRIBUTES, OPAQUE)
				: null;
		boolean hasPlants = draws && Distance.isOwn() && !pipeline.dimension.program(ProgramId.DH_TERRAIN).reshapes();
		plants = hasPlants
				? part(ProgramId.DH_TERRAIN,
						DistantInputs.plants(corners(true, true), pipeline.properties.farPlants).changing(changing), ATTRIBUTES, OPAQUE)
				: null;
		water = draws ? part(ProgramId.DH_WATER, water(pipeline.dimension.program(ProgramId.DH_WATER)), ATTRIBUTES, OFFSET) : null;
		boxes = draws ? part(ProgramId.DH_GENERIC, DistantInputs.boxes(), DistantInputs.BOXES, GROUP) : null;
	}

	/** @return null if Distant Horizons draws by itself */
	private static String corners(boolean areListed, boolean arePlants) {
		return FarTerrain.isPossible() ? Sources.lines(FarTerrain.inputs(areListed, arePlants)) : null;
	}

	private Inputs water(Program program) {
		return !FarTerrain.isPossible() || program.reshapes() ? DistantInputs.terrain(corners(false, false))
				: DistantInputs.water(corners(false, false), isBlended(program),
						pipeline.properties.hasPlainWater || program.standsInForTexture());
	}

	private static boolean isBlended(Program program) {
		var ofFirst = program.drawBuffers.length == 0 ? program.blend
				: program.bufferBlends.getOrDefault(program.drawBuffers[0], program.blend);
		return !Blend.OFF.equals(ofFirst);
	}

	/** From now on, whoever has far terrain draws it with these programs. */
	void start() {
		var distance = pipeline.world.distance;
		distance.isKnownToPack = terrain != null && !areForNear;
		if (areForNear && Stream.of(shadow, shadowOfWater).anyMatch(part -> part != null && Pipeline.doesMore(shader(part)))) {
			// Often it collects the blocks around the player for light of its own, which is none of our business
			shadow = null;
			shadowOfWater = null;
		}
		distance.isTakenForNear = areForNear && parts().noneMatch(part -> Pipeline.doesMore(shader(part)));
		if (areForNear && !distance.isTakenForNear) {
			LOG.info("This shader pack does more with blocks than to draw them, so it does not get far terrain");
		}
		nameBlocks();
		if (terrain != null && FarTerrain.isPossible()) {
			FarTerrain.get().restart(terrain.variant.handle().shader.reshapes());
		}
		if (!Distance.isOwn()) {
			DistantHorizons.start(this);
		}
	}

	/** Once the pack has other numbers for its blocks. */
	void nameBlocks() {
		if (areForNear) {
			FarTextures.name(pipeline.packIds::block);
		}
	}

	/** Once the programs of the picture are translated. */
	void prepareDepth() {
		if (!canDrawDepth(terrain) || plants != null && !canDrawDepth(plants)) {
			return;
		}
		try {
			var solid = pixels(terrain, 0);
			var thin = plants == null ? null : pixels(plants, 1);
			prepareMarks(solid, thin);
		} catch (PackException needsFaces) {
			LOG.info("Far terrain gets its colors face by face with this shader pack: {}", needsFaces.getMessage());
			terrainDepth = with(terrain, " for the depth", shader(terrain).depthOnly(), terrain.variant.before(), terrain.variant.after());
			plantsDepth = plants == null ? null
					: with(plants, " for the depth", shader(plants).depthOnly(), plants.variant.before(), plants.variant.after());
		}
	}

	private static Shader shader(Part part) {
		return part.variant.handle().shader;
	}

	private static boolean canDrawDepth(Part part) {
		return part != null && shader(part).depthOnly() != null;
	}

	private Shader pixels(Part part, int kind) {
		var pixels = shader(part).ofMarks(kind);
		if (pixels.blocks.stream().filter(block -> block.type().equals("buffer")).count() > MOST_BUFFERS) {
			throw new PackException("it reads more buffers than every graphics card allows for a pixel");
		}
		for (var sampler : pixels.unsized) {
			if (!pipeline.samplerUnits.hasOneSize(sampler, pixels, areForNear)) {
				throw new PackException("it leaves the size of " + sampler + " to the graphics card");
			}
		}
		return pixels;
	}

	private void prepareMarks(Shader solid, Shader thin) {
		var wish = new Directives.Buffer();
		wish.format = TextureFormat.R32UI;
		wish.clearColor = new float[] {-1, -1, -1, -1};
		marks = new Buffers("damascium_Marks", new Directives.Buffer[] {wish}, Map.of());
		var surface = marks.surface(new int[1], new boolean[1], () -> depths[0]);
		terrainDepth = with(terrain, " for the depth", shader(terrain).marking(0), surface, surface);
		terrainPixels = ofPixels(terrain, solid);
		if (plants != null) {
			plantsDepth = with(plants, " for the depth", shader(plants).marking(1), surface, surface);
			plantsPixels = ofPixels(plants, thin);
		}
	}

	private Part ofPixels(Part part, Shader shader) {
		int[] buffers = part.variant.program().drawBuffers;
		return with(part, " for its pixels", shader, pipeline.colors.surface(buffers, pipeline.sidesBefore, null),
				pipeline.colors.surface(buffers, pipeline.sidesAfter, null));
	}

	private Part with(Part part, String purpose, Shader shader, Buffers.Surface before, Buffers.Surface after) {
		var program = part.variant.program();
		var handle = pipeline.programs.add(program.name + purpose, () -> shader, ATTRIBUTES,
				any -> pipeline.samplerUnits.ofWorld(any, false, true));
		return new Part(new ProgramVariant(program, handle, before, after), OPAQUE);
	}

	void prepareShadow() {
		var ofDistant = pipeline.dimension.program(ProgramId.DH_SHADOW);
		if (areForNear) {
			shadow = shadowNearby(ProgramId.SHADOW_CUTOUT, false);
			shadowOfWater = shadowNearby(ProgramId.SHADOW_WATER, true);
		} else if (terrain != null && ofDistant != null && pipeline.properties.flag("dhShadow.enabled", true)) {
			shadow = ofShadow(ofDistant, ofDistant.name, DistantInputs.shadow(corners(false, false)));
		}
	}

	private Part shadowNearby(ProgramId id, boolean isWater) {
		var program = pipeline.dimension.terrain(id);
		var corners = isWater ? Sources.lines(FarTerrain.cutInputs()) : corners(false, false);
		return ofShadow(program, program.name + FOR_FAR, DistantInputs.shadowNearby(corners, isWater));
	}

	private Stream<Part> parts() {
		return Stream.of(terrain, plants, water, boxes, shadow, shadowOfWater).filter(Objects::nonNull);
	}

	Stream<ProgramVariant> variants() {
		return parts().map(part -> part.variant);
	}

	/** Those that draw before the opaque terrain of Minecraft has its colors. */
	Stream<ProgramVariant> early() {
		return parts().filter(part -> part != water).map(part -> part.variant);
	}

	/** @param translucent whether the deferred programs are done */
	void reportTo(BufferLeftovers leftovers, boolean translucent) {
		parts().forEach(part -> Draws.report(pipeline, leftovers, part.variant, part == shadow || part == shadowOfWater, translucent));
	}

	/** One for the terrain nearby. */
	private Part near(ProgramId id, Inputs inputs) {
		var program = pipeline.dimension.terrain(id);
		return part(program, program.name + FOR_FAR, inputs, ATTRIBUTES, OPAQUE, () -> depths[0]);
	}

	private Part part(ProgramId id, Inputs inputs, List<String> attributes, List<String> uniforms) {
		var program = pipeline.dimension.program(id);
		return part(program, program.name, inputs, attributes, uniforms, () -> depths[0]);
	}

	private Part ofShadow(Program program, String name, Inputs inputs) {
		var surface = pipeline.shadowSurface(program);
		return new Part(new ProgramVariant(program, handle(program, name, inputs, ATTRIBUTES), surface, surface), OFFSET);
	}

	private Part part(Program program, String name, Inputs inputs, List<String> attributes, List<String> uniforms, IntSupplier depth) {
		return new Part(new ProgramVariant(program, handle(program, name, inputs, attributes),
				pipeline.colors.surface(program.drawBuffers, pipeline.sidesBefore, depth),
				pipeline.colors.surface(program.drawBuffers, pipeline.sidesAfter, depth)), uniforms);
	}

	private PipelinePrograms.Handle handle(Program program, String name, Inputs inputs, List<String> attributes) {
		return pipeline.programs.add(name, () -> program.translate(inputs, AlphaTest.OFF), attributes,
				shader -> pipeline.samplerUnits.ofWorld(shader, false, true));
	}

	/** Before the framebuffers are made. */
	void resize(int width, int height) {
		glDeleteTextures(depths);
		for (int i = 0; i < depths.length; i++) {
			depths[i] = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(depths[i], 1, GL_DEPTH_COMPONENT32F, terrain == null ? 1 : width, terrain == null ? 1 : height);
			GlTextures.setSampling(depths[i], GL_NEAREST);
		}
		if (clearing == 0) {
			clearing = glCreateFramebuffers();
		}
		glNamedFramebufferTexture(clearing, GL_DEPTH_ATTACHMENT, depths[0], 0);
		if (areForNear) {
			joined.resize(depths[1]);
		}
		if (marks != null) {
			marks.create(width, height);
		}
		isDirty = true;
	}

	/** At the start of each picture. */
	void begin() {
		if (areForNear) {
			joined.begin();
		}
		if (isDirty) {
			// NVIDIA only skips what is hidden, before its shader runs, if the depth was cleared as part of a framebuffer
			RenderSystem.depthMask(true);
			glClearNamedFramebufferfv(clearing, GL_DEPTH, 0, FARTHEST);
			if (!areForNear) {
				glClearTexImage(depths[1], 0, GL_DEPTH_COMPONENT, GL_FLOAT, FARTHEST);
			}
			if (marks != null) {
				marks.clear(false, null);
			}
			isDirty = false;
		}
		if (marks != null) {
			pipeline.units.bind(TextureUnits.MARKS, marks.texture(0, false));
		}
		for (int i = 0; i < depths.length; i++) {
			pipeline.units.bind(TextureUnits.DISTANT_DEPTHS + i, depths[i]);
		}
	}

	/** Once everything solid is there but the hand. */
	void beforeHand() {
		if (areForNear) {
			joined.join(depths[0]);
		}
	}

	/** Once far water is there, before that nearby. */
	void afterWater() {
		if (areForNear) {
			joined.joinWater();
		}
	}

	/** Once the whole world is there. */
	void lookAtRing() {
		// From below the water, packs often show nothing of what is far away
		if (ring != null && !Frame.isInFluid()) {
			var world = pipeline.world;
			ring.look(pipeline.depth(), world.projection, depths[0], world.distance.projection, world.view, world.camera().y,
					pipeline.width(), pipeline.height());
		}
	}

	/** @return as {@link TerrainPasses#fillsRing} */
	boolean fillsRing(double begin, double end, double sea) {
		return ring == null || ring.isFilled(begin, end, sea);
	}

	/** @return as {@link TerrainPasses#depthBehind} */
	int depthBehind() {
		return areForNear ? joined.texture() : 0;
	}

	void beforeTranslucent() {
		if (isDirty && !areForNear) {
			GlTextures.copy(depths[0], depths[1], pipeline.width(), pipeline.height());
		}
	}

	boolean isShadow() {
		return pipeline.terrain.isShadow;
	}

	/** Whether this one leaves out by itself what NearEdge leaves to the blocks. */
	static boolean isShared(Part part) {
		return part.uniforms == SHARED;
	}

	/** Whether it is made of {@link FarTerrain#cutInputs}. */
	boolean isCut(Part part) {
		return areForNear && (part == water || part == shadowOfWater);
	}

	/** Whether this pass is drawn at all. */
	boolean isDrawn() {
		return Frame.isDrawing() && (isShadow() ? shadow : terrain) != null;
	}

	/** The texture with the depth that the terrain is drawn into. */
	int depth() {
		return depths[0];
	}

	/** The program that draws right now, null for none. */
	Part part(boolean translucent) {
		if (isShadow()) {
			return translucent && shadowOfWater != null ? shadowOfWater : shadow;
		}
		return translucent ? water : terrain;
	}

	/** Whether the pack wants to have the clouds of Distant Horizons. */
	boolean hasClouds() {
		String wish = pipeline.properties.text("dhClouds");
		return wish == null ? !"off".equals(pipeline.properties.clouds()) : !wish.trim().equals("off");
	}

	/** Packs compare the depth of water with the one behind it, so both have to be of the same kind. */
	Matrix4f projection(Part part) {
		return areForNear && part == water ? pipeline.world.projection : pipeline.world.distance.projection;
	}

	/** Binds everything but the vertices. */
	void use(Part part) {
		var world = pipeline.world;
		world.draw.reset(!areForNear ? RenderStage.NONE
				: part == water || part == shadowOfWater ? RenderStage.TERRAIN_TRANSLUCENT
						: RenderStage.TERRAIN_SOLID);
		world.draw.view = isShadow() ? world.shadowView : world.view;
		world.draw.projection = isShadow() ? world.shadowProjection : projection(part);
		Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
		pipeline.textures.bindStorages();
		BufferUploader.invalidate();
		restoreBlending();
		ScreenQuad.forgetBinding();
		RenderSystem.setShaderTexture(TextureUnits.ALBEDO, InventoryMenu.BLOCK_ATLAS);
		if (areForNear) {
			// No texture has the number 0, so it has no maps either
			pipeline.bindSurfaceMaps(0);
			pipeline.units.bind(TextureUnits.WHITE, plain.texture());
			if (part == water) {
				pipeline.units.bind(TextureUnits.NEAR_DEPTH, pipeline.depth());
				joined.waterFollows();
			}
		}
		restoresBlending = part.variant.use(pipeline);
		if (part.uniforms == SHARED) {
			glProgramUniform4fv(part.id(), part.location(RING), FarTerrain.get().edge.describe(world.camera().y));
		}
		if (part.uniforms == OPAQUE) {
			pipeline.units.bind(TextureUnits.NEAR_DEPTH, pipeline.depth());
			glProgramUniform1i(part.id(), part.location(IS_NEAR_DRAWN), leavesOutHidden() ? 1 : 0);
		}
		isDirty |= !isShadow();
	}

	private boolean leavesOutHidden() {
		return pipeline.skyBehindTerrain.coversDistant() && (ring == null || !ring.wantsHidden());
	}

	/** While the shadow is drawn, Distant Horizons only comes when it is called. */
	void beginShadow() {
		if (terrain != null && !Distance.isOwn()) {
			DistantHorizons.beginShadow();
		}
	}

	/**
	 * How far away anything that throws a shadow may be. Packs that know far terrain have it in their shadows because there is no limit.
	 */
	float shadowReach() {
		float reach = pipeline.terrain.shadowReach();
		return areForNear && reach >= 0 ? reach : FarLight.ENDLESS;
	}

	boolean hasShadow() {
		return shadow != null;
	}

	void drawShadow(boolean translucent) {
		if (shadow == null || !Settings.get().horizonShadows) {
			return;
		}
		if (pipeline.world.distance.drawsHorizon()) {
			DistantDraws.drawHorizon(this, !translucent);
		} else if (!Distance.isOwn()) {
			DistantHorizons.drawShadow(translucent);
		}
	}

	void endShadow() {
		if (terrain != null && !Distance.isOwn()) {
			DistantHorizons.endShadow();
		}
	}

	private void restoreBlending() {
		if (restoresBlending) {
			Blending.restore();
			restoresBlending = false;
		}
	}

	/** Leaves everything as Minecraft expects it. */
	void end() {
		restoreBlending();
		if (areForNear) {
			pipeline.textures.bindWhite();
		}
		glBindVertexArray(0);
		glUseProgram(0);
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.depthFunc(GL_LEQUAL);
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
		Minecraft.getInstance().gameRenderer.lightTexture().turnOffLightLayer();
		ScreenQuad.forgetBinding();
	}

	void delete() {
		if (terrain != null && FarTerrain.isPossible()) {
			FarTerrain.get().forgetPrograms();
		}
		glDeleteTextures(depths);
		glDeleteFramebuffers(clearing);
		if (ring != null) {
			ring.delete();
		}
		if (areForNear) {
			joined.delete();
			plain.delete();
		}
		if (marks != null) {
			marks.delete();
		}
	}
}
