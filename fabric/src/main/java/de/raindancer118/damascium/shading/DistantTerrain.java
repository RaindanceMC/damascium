package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

/**
 * The programs and the depth that a pack has for the terrain of Distant Horizons. {@link DistantHorizons} draws with them.
 *
 * <p>Which program draws what, into which textures and when the depth is copied is the way of Iris (DHCompatInternal,
 * IrisLodRenderProgram, LodRendererEvents, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class DistantTerrain {
	/** One of the programs, with its uniforms that change from draw to draw */
	static final class Part {
		final ProgramVariant variant;
		private final List<String> uniforms;
		private int[] places;

		private Part(ProgramVariant variant, List<String> uniforms) {
			this.variant = variant;
			this.uniforms = uniforms;
		}

		int id() {
			return variant.handle().linked.id;
		}

		/** @param uniform its place in the list */
		int place(int uniform) {
			if (places == null) {
				places = uniforms.stream().mapToInt(name -> glGetUniformLocation(id(), name)).toArray();
			}
			return places[uniform];
		}
	}

	private static final List<String> OFFSET = List.of("iris_ModelOffset");
	/** In the order of {@link DistantHorizons} */
	private static final List<String> GROUP = List.of("iris_GroupChunk", "iris_GroupInChunk", "iris_CameraChunk", "iris_CameraInChunk",
			"iris_BoxLight");

	final Pipeline pipeline;
	/** All of these are null if the pack does not know Distant Horizons, nothing of it is visible then */
	final Part terrain;
	final Part water;
	final Part boxes;
	/** Null if far terrain throws no shadow */
	Part shadow;
	/** With water and without, the first one is drawn into */
	private final int[] depths = new int[2];
	/** Holds nothing but the depth that is drawn into */
	private int clearing;
	private boolean isDirty;
	private boolean restores;

	DistantTerrain(Pipeline pipeline) {
		this.pipeline = pipeline;
		boolean draws = Distance.isDrawn() && pipeline.dimension.program(ProgramId.DH_TERRAIN) != null;
		terrain = draws ? part(ProgramId.DH_TERRAIN, DistantInputs.terrain(), DistantInputs.TERRAIN, OFFSET, false) : null;
		water = draws ? part(ProgramId.DH_WATER, DistantInputs.terrain(), DistantInputs.TERRAIN, OFFSET, false) : null;
		boxes = draws ? part(ProgramId.DH_GENERIC, DistantInputs.boxes(), DistantInputs.BOXES, GROUP, false) : null;
	}

	void prepareShadow() {
		if (terrain != null && pipeline.dimension.program(ProgramId.DH_SHADOW) != null
				&& pipeline.properties.flag("dhShadow.enabled", true)) {
			shadow = part(ProgramId.DH_SHADOW, DistantInputs.terrain(), DistantInputs.TERRAIN, OFFSET, true);
		}
	}

	private Stream<Part> parts() {
		return Stream.of(terrain, water, boxes, shadow).filter(Objects::nonNull);
	}

	Stream<ProgramVariant> variants() {
		return parts().map(part -> part.variant);
	}

	/** @param translucent whether the deferred programs are done */
	void tell(BufferLeftovers leftovers, boolean translucent) {
		parts().forEach(part -> Draws.tell(pipeline, leftovers, part.variant, part == shadow, translucent));
	}

	private Part part(ProgramId id, Inputs inputs, List<String> attributes, List<String> uniforms, boolean isShadow) {
		var program = pipeline.dimension.program(id);
		var handle = pipeline.programs.add(program.name, () -> program.translate(inputs, AlphaTest.OFF), attributes,
				shader -> pipeline.units(shader, false, true));
		var before = isShadow
				? pipeline.shadowColors.surface(program.drawBuffers, new boolean[pipeline.shadowColors.count()], pipeline::shadowDepth)
				: pipeline.colors.surface(program.drawBuffers, pipeline.sidesBefore, () -> depths[0]);
		var after = isShadow ? before : pipeline.colors.surface(program.drawBuffers, pipeline.sidesAfter, () -> depths[0]);
		return new Part(new ProgramVariant(program, handle, before, after), uniforms);
	}

	/** Before the framebuffers are made */
	void resize(int width, int height) {
		glDeleteTextures(depths);
		for (int i = 0; i < depths.length; i++) {
			int texture = depths[i] = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(texture, 1, GL_DEPTH_COMPONENT32F, terrain == null ? 1 : width, terrain == null ? 1 : height);
			glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
			glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
			glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		}
		if (clearing == 0) {
			clearing = glCreateFramebuffers();
		}
		glNamedFramebufferTexture(clearing, GL_DEPTH_ATTACHMENT, depths[0], 0);
		isDirty = true;
	}

	void begin() {
		if (isDirty) {
			// NVIDIA only skips what is hidden, before its shader runs, if the depth was cleared as part of a framebuffer
			RenderSystem.depthMask(true);
			glClearNamedFramebufferfv(clearing, GL_DEPTH, 0, new float[] {1});
			glClearTexImage(depths[1], 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[] {1});
			isDirty = false;
		}
		for (int i = 0; i < depths.length; i++) {
			pipeline.units.bind(TextureUnits.DISTANT_DEPTHS + i, depths[i]);
		}
	}

	void beforeTranslucent() {
		if (isDirty) {
			glCopyImageSubData(depths[0], GL_TEXTURE_2D, 0, 0, 0, 0, depths[1], GL_TEXTURE_2D, 0, 0, 0, 0, pipeline.width(),
					pipeline.height(), 1);
		}
	}

	boolean isShadow() {
		return pipeline.terrain.isShadow;
	}

	/** Whether this pass is drawn at all */
	boolean draws() {
		return Frame.isDrawing() && (isShadow() ? shadow : terrain) != null;
	}

	Part part(boolean translucent) {
		return isShadow() ? shadow : translucent ? water : terrain;
	}

	/** Whether the pack wants to have the clouds of Distant Horizons */
	boolean hasClouds() {
		String wish = pipeline.properties.text("dhClouds");
		return wish == null ? !"off".equals(pipeline.properties.clouds()) : !wish.trim().equals("off");
	}

	/** Binds everything but the vertices. */
	void use(Part part) {
		var world = pipeline.world;
		world.stage = RenderStage.NONE;
		world.entity = world.blockEntity = world.item = 0;
		world.drawView = isShadow() ? world.shadowView : world.view;
		world.drawProjection = isShadow() ? world.shadowProjection : world.distance.projection;
		Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
		pipeline.textures.bindStorages();
		BufferUploader.invalidate();
		restoreBlending();
		ScreenQuad.forgetBinding();
		restores = part.variant.use(pipeline);
		isDirty |= !isShadow();
	}

	/** While the shadow is drawn, Distant Horizons only comes when it is called. */
	void beginShadow() {
		if (terrain != null) {
			DistantHorizons.beginShadow();
		}
	}

	boolean hasShadow() {
		return shadow != null;
	}

	void drawShadow(boolean translucent) {
		if (shadow != null) {
			DistantHorizons.drawShadow(translucent);
		}
	}

	void endShadow() {
		if (terrain != null) {
			DistantHorizons.endShadow();
		}
	}

	private void restoreBlending() {
		if (restores) {
			Blending.restore();
			restores = false;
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
		glDeleteTextures(depths);
		glDeleteFramebuffers(clearing);
	}
}
