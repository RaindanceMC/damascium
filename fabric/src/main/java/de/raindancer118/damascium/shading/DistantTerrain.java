package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.List;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * The programs and the depth that a pack has for the terrain of Distant Horizons. {@link DistantHorizons} draws with them.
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

		/** @param uniform its place in the list of {@link #OFFSET}, {@link #OPAQUE} or {@link #GROUP} */
		int location(int uniform) {
			if (locations == null) {
				locations = uniforms.stream().mapToInt(name -> glGetUniformLocation(id(), name)).toArray();
			}
			return locations[uniform];
		}
	}

	private static final float[] FARTHEST = {1};
	private static final List<String> OFFSET = List.of("iris_ModelOffset");
	private static final List<String> OPAQUE = List.of("iris_ModelOffset", "iris_IsNearDrawn");
	private static final int IS_NEAR_DRAWN = 1;
	/** In the order of {@link DistantHorizons}. */
	private static final List<String> GROUP = List.of("iris_GroupChunk", "iris_GroupInChunk", "iris_CameraChunk", "iris_CameraInChunk",
			"iris_BoxLight");

	/** {@link FarTerrain} finds the corners without any. */
	private static final List<String> ATTRIBUTES = FarTerrain.isPossible() ? List.of() : DistantInputs.TERRAIN;

	final Pipeline pipeline;
	/** All of these are null if the pack does not know Distant Horizons, nothing of it is visible then. */
	final Part terrain;
	/** Null as well if the pack makes other faces out of what it gets, or if they come from Distant Horizons, which has no plants. */
	final Part plants;
	/** Without colors, both null if the pack does more with a pixel than to color it. */
	Part terrainDepth;
	Part plantsDepth;
	final Part water;
	final Part boxes;
	/** Null if far terrain throws no shadow. */
	Part shadow;
	/** With water and without, the first one is drawn into. */
	private final int[] depths = new int[2];
	/** Holds nothing but the depth that is drawn into. */
	private int clearing;
	/** Whether anything was drawn into the depth since it was cleared. */
	private boolean isDirty;
	private boolean restoresBlending;

	DistantTerrain(Pipeline pipeline) {
		this.pipeline = pipeline;
		boolean draws = Distance.isDrawn() && pipeline.dimension.program(ProgramId.DH_TERRAIN) != null;
		terrain = draws ? part(ProgramId.DH_TERRAIN, DistantInputs.opaqueTerrain(corners(true, false)), ATTRIBUTES, OPAQUE, false)
				: null;
		boolean hasPlants = draws && Distance.isOwn() && !pipeline.dimension.program(ProgramId.DH_TERRAIN).reshapes();
		plants = hasPlants ? part(ProgramId.DH_TERRAIN, DistantInputs.plants(corners(true, true)), ATTRIBUTES, OPAQUE, false) : null;
		water = draws ? part(ProgramId.DH_WATER, water(pipeline.dimension.program(ProgramId.DH_WATER)), ATTRIBUTES, OFFSET, false) : null;
		boxes = draws ? part(ProgramId.DH_GENERIC, DistantInputs.boxes(), DistantInputs.BOXES, GROUP, false) : null;
	}

	/** @return null if Distant Horizons draws by itself */
	private static String corners(boolean areListed, boolean arePlants) {
		return FarTerrain.isPossible() ? Sources.lines(FarTerrain.inputs(areListed, arePlants)) : null;
	}

	private static Inputs water(Program program) {
		if (!FarTerrain.isPossible() || program.reshapes()) {
			return DistantInputs.terrain(corners(false, false));
		}
		var ofFirst = program.drawBuffers.length == 0 ? program.blend
				: program.bufferBlends.getOrDefault(program.drawBuffers[0], program.blend);
		return DistantInputs.water(corners(false, false), !Blend.OFF.equals(ofFirst));
	}

	/** From now on, whoever has far terrain draws it with these programs. */
	void start() {
		pipeline.world.distance.isKnownToPack = terrain != null;
		if (terrain != null && FarTerrain.isPossible()) {
			FarTerrain.get().restart(terrain.variant.handle().shader.reshapes());
		}
		if (!Distance.isOwn()) {
			DistantHorizons.start(this);
		}
	}

	/** Once the programs of the picture are translated. */
	void prepareDepth() {
		terrainDepth = depthOf(terrain);
		plantsDepth = depthOf(plants);
		if (plants != null && plantsDepth == null) {
			terrainDepth = null;
		}
	}

	private Part depthOf(Part part) {
		var shader = part == null ? null : part.variant.handle().shader.depthOnly();
		if (shader == null) {
			return null;
		}
		var colored = part.variant;
		var handle = pipeline.programs.add(colored.program().name + " for the depth", () -> shader, ATTRIBUTES,
				any -> pipeline.samplerUnits.ofWorld(any, false, true));
		return new Part(new ProgramVariant(colored.program(), handle, colored.before(), colored.after()), OPAQUE);
	}

	void prepareShadow() {
		if (terrain != null && pipeline.dimension.program(ProgramId.DH_SHADOW) != null
				&& pipeline.properties.flag("dhShadow.enabled", true)) {
			shadow = part(ProgramId.DH_SHADOW, DistantInputs.terrain(corners(false, false)), ATTRIBUTES, OFFSET, true);
		}
	}

	private Stream<Part> parts() {
		return Stream.of(terrain, plants, water, boxes, shadow).filter(Objects::nonNull);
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
		parts().forEach(part -> Draws.report(pipeline, leftovers, part.variant, part == shadow, translucent));
	}

	private Part part(ProgramId id, Inputs inputs, List<String> attributes, List<String> uniforms, boolean isShadow) {
		var program = pipeline.dimension.program(id);
		var handle = pipeline.programs.add(program.name, () -> program.translate(inputs, AlphaTest.OFF), attributes,
				shader -> pipeline.samplerUnits.ofWorld(shader, false, true));
		if (isShadow) {
			var surface = pipeline.shadowSurface(program);
			return new Part(new ProgramVariant(program, handle, surface, surface), uniforms);
		}
		IntSupplier depth = () -> depths[0];
		return new Part(new ProgramVariant(program, handle, pipeline.colors.surface(program.drawBuffers, pipeline.sidesBefore, depth),
				pipeline.colors.surface(program.drawBuffers, pipeline.sidesAfter, depth)), uniforms);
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
		isDirty = true;
	}

	/** At the start of each picture. */
	void begin() {
		if (isDirty) {
			// NVIDIA only skips what is hidden, before its shader runs, if the depth was cleared as part of a framebuffer
			RenderSystem.depthMask(true);
			glClearNamedFramebufferfv(clearing, GL_DEPTH, 0, FARTHEST);
			glClearTexImage(depths[1], 0, GL_DEPTH_COMPONENT, GL_FLOAT, FARTHEST);
			isDirty = false;
		}
		for (int i = 0; i < depths.length; i++) {
			pipeline.units.bind(TextureUnits.DISTANT_DEPTHS + i, depths[i]);
		}
	}

	void beforeTranslucent() {
		if (isDirty) {
			GlTextures.copy(depths[0], depths[1], pipeline.width(), pipeline.height());
		}
	}

	boolean isShadow() {
		return pipeline.terrain.isShadow;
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
			return shadow;
		}
		return translucent ? water : terrain;
	}

	/** Whether the pack wants to have the clouds of Distant Horizons. */
	boolean hasClouds() {
		String wish = pipeline.properties.text("dhClouds");
		return wish == null ? !"off".equals(pipeline.properties.clouds()) : !wish.trim().equals("off");
	}

	/** Binds everything but the vertices. */
	void use(Part part) {
		var world = pipeline.world;
		world.draw.reset(RenderStage.NONE);
		world.draw.view = isShadow() ? world.shadowView : world.view;
		world.draw.projection = isShadow() ? world.shadowProjection : world.distance.projection;
		Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
		pipeline.textures.bindStorages();
		BufferUploader.invalidate();
		restoreBlending();
		ScreenQuad.forgetBinding();
		RenderSystem.setShaderTexture(TextureUnits.ALBEDO, InventoryMenu.BLOCK_ATLAS);
		restoresBlending = part.variant.use(pipeline);
		if (part.uniforms == OPAQUE) {
			pipeline.units.bind(TextureUnits.NEAR_DEPTH, pipeline.depth());
			glProgramUniform1i(part.id(), part.location(IS_NEAR_DRAWN), pipeline.skyBehindTerrain.coversDistant() ? 1 : 0);
		}
		isDirty |= !isShadow();
	}

	/** While the shadow is drawn, Distant Horizons only comes when it is called. */
	void beginShadow() {
		if (terrain != null && !Distance.isOwn()) {
			DistantHorizons.beginShadow();
		}
	}

	boolean hasShadow() {
		return shadow != null;
	}

	void drawShadow(boolean translucent) {
		if (shadow == null || !Settings.get().horizonShadows) {
			return;
		}
		if (Distance.isOwn()) {
			DistantDraws.drawHorizon(this, !translucent);
		} else {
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
	}
}
