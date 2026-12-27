package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeDeferredRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeGenericObjectRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * Has the terrain of Distant Horizons drawn with the programs of a pack, through its public interface. Only this class and those that it
 * hands to the mod know its types, so nobody may touch them before {@link Distance#isDrawn} said yes.
 *
 * <p>On these versions the mod may draw by itself in ways that a pack cannot follow. So it only picks its sections, when it is told to, and
 * {@link DistantRenderer} does the rest.
 */
final class DistantHorizons {
	private static final int API = 7;
	private static final int API_MINOR = 3;
	/** The terrain begins closer to the camera than without a pack, which hides the seam. */
	private static final float OVERLAP = 0.2F;
	private static final IDhApiCullingFrustum LIGHT = new DistantFrustum();

	/** What is drawn with, null without a pack. */
	private static DistantTerrain current;
	/** The program of the pass at hand. */
	private static DistantTerrain.Part part;
	private static DistantDefinition definition;
	/** What Distant Horizons calls the level that is shown. Its lists know only the server's in a world of one's own. */
	private static WeakReference<IDhApiLevelWrapper> level = new WeakReference<>(null);
	private static boolean answersEvents;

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
		return DhApi.Delayed.configs != null && DhApi.Delayed.renderProxy != null
				&& DhApi.Delayed.configs.graphics().renderingEnabled().getValue() && own() != null;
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

	/** From now on Distant Horizons only draws when it is asked to, and with these programs, until {@link #stop}. */
	static void start(DistantTerrain terrain) {
		if (!answersEvents) {
			answersEvents = true;
			answerEvents();
		}
		current = terrain;
		var own = own();
		if (definition == null || definition.own != own) {
			definition = new SilentDefinition(own);
		}
		DhApi.overrides.bind(AbstractDhApiRenderDefinition.class, definition);
		DhApi.Delayed.renderProxy.setDeferTransparentRendering(true);
		var graphics = DhApi.Delayed.configs.graphics();
		if (graphics.overdrawPreventionRadius().getTrueValue() < 0) {
			graphics.overdrawPreventionRadius().setValue(OVERLAP, "Damascium");
		}
	}

	static void stop() {
		if (current == null) {
			return;
		}
		current = null;
		DhApi.overrides.unbind(AbstractDhApiRenderDefinition.class, definition);
		DhApi.Delayed.renderProxy.setUseDhRenderInjections(true);
		DhApi.Delayed.renderProxy.setDeferTransparentRendering(false);
		var graphics = DhApi.Delayed.configs.graphics();
		graphics.overdrawPreventionRadius().clearValue();
	}

	/** Into the buffers of the pack, before the terrain nearby or after it. */
	static void draw(boolean isOpaque) {
		if (current != null && current.isDrawn()) {
			var world = current.pipeline.world;
			draw(world.view, world.projection, !isOpaque);
			current.end();
		}
	}

	private static void draw(Matrix4f view, Matrix4f projection, boolean translucent) {
		var wrapper = level();
		if (wrapper == null) {
			return;
		}
		part = current.part(translucent);
		try {
			DhApi.Delayed.renderProxy.renderLodPass(matrix(view), matrix(projection), current.pipeline.world.partialTick, wrapper,
					translucent);
		} finally {
			part = null;
		}
	}

	/** @return null if Distant Horizons has not named it yet. It does as soon as it wants to draw by itself */
	private static IDhApiLevelWrapper level() {
		var known = level.get();
		boolean isShown = known != null && known.getWrappedMcObject() == Minecraft.getInstance().level;
		DhApi.Delayed.renderProxy.setUseDhRenderInjections(!isShown);
		return isShown ? known : null;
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
		DhApi.events.bind(DhApiBeforeGenericObjectRenderEvent.class, new DhApiBeforeGenericObjectRenderEvent() {
			@Override
			public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
				boolean areClouds = "clouds".equalsIgnoreCase(event.value.resourceLocationPath);
				if (current != null && (current.isShadow() || areClouds && !current.hasClouds())) {
					event.cancelEvent();
				}
			}
		});
	}

	private static void begin(DhApiCancelableEventParam<DhApiRenderParam> event) {
		if (current != null && part == null) {
			level = new WeakReference<>(event.value.clientLevelWrapper);
			event.cancelEvent();
		}
	}

	// Shadow

	static void beginShadow() {
		DhApi.overrides.bind(IDhApiCullingFrustum.class, LIGHT);
	}

	static void drawShadow(boolean translucent) {
		var world = current.pipeline.world;
		draw(world.shadowView, world.shadowProjection, translucent);
	}

	static void endShadow() {
		DhApi.overrides.unbind(IDhApiCullingFrustum.class, LIGHT);
	}

	/** Theirs go row by row. */
	private static DhApiMat4f matrix(Matrix4f from) {
		return new DhApiMat4f(from.transpose(new Matrix4f()).get(new float[16]));
	}
}
