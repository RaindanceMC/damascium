package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiGenericObjectShaderProgram;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.*;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.*;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.*;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBoxGroupShading;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/**
 * Lets Distant Horizons draw its terrain with the programs of a pack, through its public interface. The only class that knows types of
 * the mod, so nobody may touch it before {@link Distance#isDrawn} said yes.
 *
 * <p>Which events are answered how comes from Iris (LodRendererEvents, IrisLodRenderProgram, IrisGenericRenderProgram, LGPL-3.0,
 * https://github.com/IrisShaders/Iris). Distant Horizons only knows by name that Iris wants other vertices and a depth that is not
 * reversed, so {@link Definition} asks for them instead.
 */
final class DistantHorizons {
	private static final int API = 7;
	private static final int API_MINOR = 3;
	/** The terrain begins closer to the camera than without a pack, which hides the seam itself. The value of Iris in Distant Horizons */
	private static final float OVERLAP = 0.2F;
	private static final int TERRAIN_VERTEX = 16;
	private static final int BOX_VERTEX = 12;

	private static boolean hasEvents;
	/** What is drawn with, null without a pack */
	private static DistantTerrain current;
	private static DistantTerrain.Part part;
	private static Definition definition;
	private static WeakReference<IDhApiLevelWrapper> level = new WeakReference<>(null);
	private static int terrainVertices;
	private static int boxVertices;

	private DistantHorizons() {
	}

	static boolean isKnown() {
		return DhApi.getApiMajorVersion() == API && DhApi.getApiMinorVersion() >= API_MINOR;
	}

	static boolean isDrawing() {
		if (DhApi.Delayed.configs == null || DhApi.Delayed.renderProxy == null || !DhApi.Delayed.configs.graphics().renderingEnabled().getValue()) {
			return false;
		}
		var own = own();
		return own != null && own.getRenderApi() == EDhApiRenderingApi.OPEN_GL && own.isNativeRenderer();
	}

	/** How Distant Horizons draws by itself */
	private static AbstractDhApiRenderDefinition own() {
		return DhApi.overrides.get(AbstractDhApiRenderDefinition.class, -1);
	}

	static float near(float partialTick) {
		return DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(partialTick);
	}

	static int chunks() {
		return DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
	}

	static void start(DistantTerrain terrain) {
		current = terrain;
		if (!hasEvents) {
			hasEvents = true;
			answerEvents();
		}
		var own = own();
		if (definition == null || definition.own != own) {
			definition = new Definition(own);
		}
		DhApi.overrides.bind(AbstractDhApiRenderDefinition.class, definition);
		DhApi.overrides.bind(IDhApiFramebuffer.class, SURFACE);
		DhApi.overrides.bind(IDhApiShaderProgram.class, TERRAIN);
		DhApi.overrides.bind(IDhApiGenericObjectShaderProgram.class, BOXES);
		DhApi.Delayed.renderProxy.setDeferTransparentRendering(true);
		var overlap = DhApi.Delayed.configs.graphics().overdrawPreventionRadius();
		if (overlap.getTrueValue() < 0) {
			overlap.setValue(OVERLAP, "Damascium");
		}
	}

	static void stop() {
		if (current == null) {
			return;
		}
		current = null;
		part = null;
		DhApi.overrides.unbind(AbstractDhApiRenderDefinition.class, definition);
		DhApi.overrides.unbind(IDhApiFramebuffer.class, SURFACE);
		DhApi.overrides.unbind(IDhApiShaderProgram.class, TERRAIN);
		DhApi.overrides.unbind(IDhApiGenericObjectShaderProgram.class, BOXES);
		DhApi.Delayed.renderProxy.setDeferTransparentRendering(false);
		DhApi.Delayed.configs.graphics().overdrawPreventionRadius().clearValue();
	}

	private static void answerEvents() {
		DhApi.events.bind(DhApiBeforeRenderEvent.class, new DhApiBeforeRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				begin(event);
			}
		});
		DhApi.events.bind(DhApiBeforeDeferredRenderEvent.class, new DhApiBeforeDeferredRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				begin(event);
			}
		});
		DhApi.events.bind(DhApiBeforeTextureClearEvent.class, new DhApiBeforeTextureClearEvent() {
			@Override
			public void beforeClear(DhApiCancelableEventParam<DhApiRenderParam> event) {
				cancel(event, current != null);
			}
		});
		DhApi.events.bind(DhApiBeforeRenderPassEvent.class, new DhApiBeforeRenderPassEvent() {
			@Override
			public void beforeRender(DhApiEventParam<DhApiRenderParam> event) {
				if (part != null) {
					use(part);
					if (current.isShadow() || event.value.renderPass == EDhApiRenderPass.TRANSPARENT) {
						RenderSystem.disableCull();
					}
				}
			}
		});
		DhApi.events.bind(DhApiBeforeGenericObjectRenderEvent.class, new DhApiBeforeGenericObjectRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
				cancel(event, current != null && (part == null || current.isShadow() || "clouds".equalsIgnoreCase(event.value.resourceLocationPath) && !current.hasClouds()));
			}
		});
		DhApi.events.bind(DhApiBeforeApplyShaderRenderEvent.class, new DhApiBeforeApplyShaderRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
				cancel(event, current != null);
			}
		});
		DhApi.events.bind(DhApiBeforeRenderCleanupEvent.class, new DhApiBeforeRenderCleanupEvent() {
			@Override
			public void beforeCleanup(DhApiEventParam<DhApiRenderParam> event) {
				if (part != null) {
					current.end();
				}
			}
		});
	}

	private static void begin(DhApiCancelableEventParam<DhApiRenderParam> event) {
		part = null;
		if (current == null) {
			return;
		}
		if (event.value.clientLevelWrapper != level.get()) {
			level = new WeakReference<>(event.value.clientLevelWrapper);
		}
		if (current.draws()) {
			part = current.part(event.value.renderPass == EDhApiRenderPass.TRANSPARENT);
		} else {
			event.cancelEvent();
		}
	}

	private static void use(DistantTerrain.Part part) {
		try {
			current.use(part);
		} catch (RuntimeException broken) {
			Distance.giveUp(broken);
		}
	}

	private static void cancel(DhApiCancelableEventParam<?> event, boolean yes) {
		if (yes) {
			event.cancelEvent();
		}
	}

	// Shadow

	/** Before the shadow is drawn. Distant Horizons would hook into the layers of the terrain by itself, but with the wrong matrices. */
	static void beginShadow() {
		DhApi.Delayed.renderProxy.setUseDhRenderInjections(false);
		DhApi.overrides.bind(IDhApiCullingFrustum.class, LIGHT);
	}

	static void drawShadow(boolean translucent) {
		var wrapper = level.get();
		if (wrapper != null && wrapper.getWrappedMcObject() == Minecraft.getInstance().level) {
			var world = current.pipeline.world;
			DhApi.Delayed.renderProxy.renderLodPass(matrix(world.shadowView), matrix(world.shadowProjection), world.partialTick, wrapper, translucent);
		}
	}

	static void endShadow() {
		DhApi.overrides.unbind(IDhApiCullingFrustum.class, LIGHT);
		DhApi.Delayed.renderProxy.setUseDhRenderInjections(true);
	}

	/** Theirs go row by row. */
	private static DhApiMat4f matrix(Matrix4f from) {
		return new DhApiMat4f(from.transpose(new Matrix4f()).get(new float[16]));
	}

	/** Leaves out what is not on the map of the shadow. */
	private static final IDhApiCullingFrustum LIGHT = new IDhApiCullingFrustum() {
		private final FrustumIntersection map = new FrustumIntersection();
		private Vec3 camera;
		private int bottom;
		private int top;

		@Override
		public void update(int bottom, int top, DhApiMat4f any) {
			this.bottom = bottom;
			this.top = top;
			camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
			var world = current.pipeline.world;
			map.set(world.shadowProjection.mul(world.shadowView, new Matrix4f()));
		}

		@Override
		public boolean intersects(int x, int z, int width, int detail) {
			float fromX = (float) (x - camera.x);
			float fromZ = (float) (z - camera.z);
			return map.testAab(fromX, (float) (bottom - camera.y), fromZ, fromX + width, (float) (top - camera.y), fromZ + width);
		}
	};

	// What Distant Horizons draws with

	private static final IDhApiFramebuffer SURFACE = new IDhApiFramebuffer() {
		@Override
		public boolean overrideThisFrame() {
			return part != null;
		}

		@Override
		public void bind() {
			glBindFramebuffer(GL_FRAMEBUFFER, getId());
		}

		@Override
		public int getId() {
			var variant = part.variant;
			return (current.pipeline.translucent ? variant.after() : variant.before()).id();
		}

		@Override
		public int getStatus() {
			return GL_FRAMEBUFFER_COMPLETE;
		}

		@Override
		public void addDepthAttachment(int texture, boolean stencil) {
			// The pack has its own
		}

		@Override
		public void addColorAttachment(int index, int texture) {
			// The pack has its own
		}

		@Override
		public void destroy() {
			// Belongs to the pipeline
		}
	};

	private static final IDhApiShaderProgram TERRAIN = new IDhApiShaderProgram() {
		@Override
		public boolean overrideThisFrame() {
			return part != null;
		}

		@Override
		public int getId() {
			return part.id();
		}

		@Override
		public void bind() {
			if (terrainVertices == 0) {
				terrainVertices = glCreateVertexArrays();
				for (int i = 0; i < 3; i++) {
					glEnableVertexArrayAttrib(terrainVertices, i);
					glVertexArrayAttribBinding(terrainVertices, i, 0);
				}
				glVertexArrayAttribIFormat(terrainVertices, 0, 4, GL_UNSIGNED_SHORT, 0);
				glVertexArrayAttribFormat(terrainVertices, 1, 4, GL_UNSIGNED_BYTE, true, 8);
				glVertexArrayAttribIFormat(terrainVertices, 2, 4, GL_UNSIGNED_BYTE, 12);
			}
			glUseProgram(part.id());
			glBindVertexArray(terrainVertices);
		}

		@Override
		public void unbind() {
			glBindVertexArray(0);
			glUseProgram(0);
		}

		@Override
		public void fillUniformData(DhApiRenderParam values) {
			// All of them are set before the first draw of a pass
		}

		@Override
		public void setModelOffsetPos(DhApiVec3f offset) {
			glProgramUniform3f(part.id(), part.place(0), offset.x, offset.y, offset.z);
		}

		@Override
		public void bindVertexBuffer(int buffer) {
			glVertexArrayVertexBuffer(terrainVertices, 0, buffer, 0, TERRAIN_VERTEX);
		}

		@Override
		public void free() {
			// Belongs to the pipeline
		}
	};

	private static final IDhApiGenericObjectShaderProgram BOXES = new IDhApiGenericObjectShaderProgram() {
		@Override
		public boolean overrideThisFrame() {
			return part != null;
		}

		@Override
		public int getId() {
			return current.boxes.id();
		}

		@Override
		public void bind(DhApiRenderParam values) {
			if (boxVertices == 0) {
				boxVertices = glCreateVertexArrays();
				glEnableVertexArrayAttrib(boxVertices, 0);
				glVertexArrayAttribBinding(boxVertices, 0, 0);
				glVertexArrayAttribFormat(boxVertices, 0, 3, GL_FLOAT, false, 0);
			}
			use(current.boxes);
			glBindVertexArray(boxVertices);
		}

		@Override
		public void unbind() {
			glBindVertexArray(0);
			glUseProgram(0);
		}

		@Override
		public void bindVertexBuffer(int buffer) {
			glVertexArrayVertexBuffer(boxVertices, 0, buffer, 0, BOX_VERTEX);
		}

		@Override
		public void fillIndirectUniformData(DhApiRenderParam values, DhApiRenderableBoxGroupShading shading, IDhApiRenderableBoxGroup group, DhApiVec3d camera) {
			var boxes = current.boxes;
			var origin = group.getOriginBlockPos();
			split(boxes, 0, origin.x, origin.y, origin.z);
			split(boxes, 2, camera.x, camera.y, camera.z);
			glProgramUniform2f(boxes.id(), boxes.place(4), group.getBlockLight(), group.getSkyLight());
		}

		/** So far away a float is too coarse for the place of a block. */
		private void split(DistantTerrain.Part boxes, int uniform, double x, double y, double z) {
			int chunkX = Mth.floor(x / 16);
			int chunkY = Mth.floor(y / 16);
			int chunkZ = Mth.floor(z / 16);
			glProgramUniform3i(boxes.id(), boxes.place(uniform), chunkX, chunkY, chunkZ);
			glProgramUniform3f(boxes.id(), boxes.place(uniform + 1), (float) (x - chunkX * 16.0), (float) (y - chunkY * 16.0), (float) (z - chunkZ * 16.0));
		}

		@Override
		public void fillSharedDirectUniformData(DhApiRenderParam values, DhApiRenderableBoxGroupShading shading, IDhApiRenderableBoxGroup group, DhApiVec3d camera) {
			throw new IllegalStateException("Only for graphics cards without instances, which no pack runs on");
		}

		@Override
		public void fillDirectUniformData(DhApiRenderParam values, IDhApiRenderableBoxGroup group, DhApiRenderableBox box, DhApiVec3d camera) {
			throw new IllegalStateException("Only for graphics cards without instances, which no pack runs on");
		}

		@Override
		public void free() {
			// Belongs to the pipeline
		}
	};

	/** Distant Horizons as it is, but with the vertices and the depth that packs know, and without what they do themselves */
	private static final class Definition extends AbstractDhApiRenderDefinition {
		private final AbstractDhApiRenderDefinition own;

		private Definition(AbstractDhApiRenderDefinition own) {
			this.own = own;
		}

		@Override
		public String getName() {
			return "Damascium";
		}

		@Override
		public EDhApiDepthDirection getDepthDirection() {
			return EDhApiDepthDirection.FORWARD_Z;
		}

		@Override
		public EDhApiTerrainVertexFormat getTerrainVertexFormat() {
			return EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE;
		}

		@Override
		public IDhApiSsaoRenderer getSsaoRenderer() {
			return values -> { };
		}

		@Override
		public IDhApiFogRenderer getFogRenderer() {
			return (values, fog) -> { };
		}

		@Override
		public IDhApiFarFadeRenderer getFarFadeRenderer() {
			return values -> { };
		}

		@Override
		public IDhApiAntiAliasRenderer getAntiAliasRenderer() {
			return values -> { };
		}

		@Override
		public IDhApiVanillaFadeRenderer getVanillaFadeRenderer() {
			return values -> { };
		}

		@Override
		public EDhApiDepthRange getDepthRange() {
			return own.getDepthRange();
		}

		@Override
		public EDhApiRenderingApi getRenderApi() {
			return own.getRenderApi();
		}

		@Override
		public boolean isNativeRenderer() {
			return own.isNativeRenderer();
		}

		@Override
		public IDhApiMetaRenderer getMetaRenderer() {
			return own.getMetaRenderer();
		}

		@Override
		public IDhApiTerrainRenderer getTerrainRenderer() {
			return own.getTerrainRenderer();
		}

		@Override
		public IDhApiDebugWireframeRenderer getDebugWireframeRenderer() {
			return own.getDebugWireframeRenderer();
		}

		@Override
		public IDhApiTestTriangleRenderer getTestTriangleRenderer() {
			return own.getTestTriangleRenderer();
		}

		@Override
		public IDhApiGenericRenderer getGenericRenderer() {
			return own.getGenericRenderer();
		}

		@Override
		public IDhApiBlockTextureAtlas getTextureAtlasWrapper() {
			return own.getTextureAtlasWrapper();
		}

		@Override
		public IDhApiVertexBufferWrapper createVboWrapper(String name) {
			return own.createVboWrapper(name);
		}

		@Override
		public IDhApiTerrainContainerUniformBufferWrapper createLodContainerUniformWrapper() {
			return own.createLodContainerUniformWrapper();
		}

		@Override
		public IDhApiGenericObjectVertexBufferContainer createGenericObjectVboContainer() {
			return own.createGenericObjectVboContainer();
		}
	}
}
