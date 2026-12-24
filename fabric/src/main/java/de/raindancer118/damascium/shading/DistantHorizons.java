package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiRenderingApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiGenericObjectShaderProgram;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.*;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.*;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.*;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * Lets Distant Horizons draw its terrain with the programs of a pack, through its public interface. Only this class and those that it hands
 * to the mod know its types, so nobody may touch them before {@link Distance#isDrawn} said yes.
 *
 * <p>Which events are answered how comes from Iris (LodRendererEvents, IrisLodRenderProgram, IrisGenericRenderProgram, LGPL-3.0,
 * https://github.com/IrisShaders/Iris). Distant Horizons only knows by name that Iris wants other vertices and a depth that is not
 * reversed, so {@link DistantDefinition} asks for them instead.
 */
final class DistantHorizons {
	private static final int API = 7;
	private static final int API_MINOR = 3;
	/** The terrain begins closer to the camera than without a pack, which hides the seam. Distant Horizons has the same value for Iris. */
	private static final float OVERLAP = 0.2F;
	private static final IDhApiFramebuffer FRAMEBUFFER = new DistantFramebuffer();
	private static final IDhApiShaderProgram TERRAIN = new DistantTerrainProgram();
	private static final IDhApiGenericObjectShaderProgram BOXES = new DistantBoxProgram();
	private static final IDhApiCullingFrustum LIGHT = new DistantFrustum();

	private static boolean hasEvents;
	/** What is drawn with, null without a pack. */
	private static DistantTerrain current;
	/** The program of the pass at hand, null if Distant Horizons draws it by itself. */
	private static DistantTerrain.Part part;
	private static DistantDefinition definition;
	/** What Distant Horizons calls the level that it has last drawn. */
	private static WeakReference<IDhApiLevelWrapper> level = new WeakReference<>(null);

	private DistantHorizons() {}

	/** Whether this version speaks the language that we know. */
	static boolean isKnown() {
		return DhApi.getApiMajorVersion() == API && DhApi.getApiMinorVersion() >= API_MINOR;
	}

	static DistantTerrain current() {
		return current;
	}

	static DistantTerrain.Part part() {
		return part;
	}

	static boolean isDrawing() {
		if (DhApi.Delayed.configs == null || DhApi.Delayed.renderProxy == null
				|| !DhApi.Delayed.configs.graphics().renderingEnabled().getValue()) {
			return false;
		}
		var own = own();
		return own != null && own.getRenderApi() == EDhApiRenderingApi.OPEN_GL && own.isNativeRenderer();
	}

	/** How Distant Horizons draws by itself. */
	private static AbstractDhApiRenderDefinition own() {
		return DhApi.overrides.get(AbstractDhApiRenderDefinition.class, -1);
	}

	static float near(float partialTick) {
		return DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(partialTick);
	}

	static int chunks() {
		return DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
	}

	/** From now on Distant Horizons draws with these programs, until {@link #stop}. */
	static void start(DistantTerrain terrain) {
		current = terrain;
		DistantRenderer.forgetPrograms();
		if (!hasEvents) {
			hasEvents = true;
			answerEvents();
		}
		var own = own();
		if (definition == null || definition.own != own) {
			definition = new DistantDefinition(own);
		}
		DhApi.overrides.bind(AbstractDhApiRenderDefinition.class, definition);
		DhApi.overrides.bind(IDhApiFramebuffer.class, FRAMEBUFFER);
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
		DhApi.overrides.unbind(IDhApiFramebuffer.class, FRAMEBUFFER);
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
					// Iris asks for back faces here, but Distant Horizons overrules it: whoever draws them pays for the reflections below
					// the water
					use(part);
				}
			}
		});
		DhApi.events.bind(DhApiBeforeGenericObjectRenderEvent.class, new DhApiBeforeGenericObjectRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
				cancel(event, current != null && (part == null || current.isShadow()
						|| "clouds".equalsIgnoreCase(event.value.resourceLocationPath) && !current.hasClouds()));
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
		if (current.isDrawn()) {
			part = current.part(event.value.renderPass == EDhApiRenderPass.TRANSPARENT);
		} else {
			event.cancelEvent();
		}
	}

	/** Binds a program with everything it needs. */
	static void use(DistantTerrain.Part part) {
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
			DhApi.Delayed.renderProxy.renderLodPass(matrix(world.shadowView), matrix(world.shadowProjection), world.partialTick, wrapper,
					translucent);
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
}
