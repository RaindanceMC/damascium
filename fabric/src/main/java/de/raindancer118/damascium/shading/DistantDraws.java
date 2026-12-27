package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL11C.GL_LEQUAL;
import static org.lwjgl.opengl.GL11C.GL_ONE;
import static org.lwjgl.opengl.GL11C.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.FarLight;
import de.raindancer118.damascium.engine.FarPainter.Layer;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.horizon.Horizon;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/** Draws far terrain with the programs of a pack, wherever it comes from. */
final class DistantDraws {
	private DistantDraws() {}

	/** Draws what is listed in {@link FarTerrain}. */
	static void draw(DistantTerrain distant, DistantTerrain.Part part, boolean isOpaque) {
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		RenderSystem.depthFunc(GL_LEQUAL);
		if (isOpaque) {
			RenderSystem.disableBlend();
		} else {
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
		}
		var pipeline = distant.pipeline;
		var world = pipeline.world;
		var bind = binding(distant, part);
		var terrain = FarTerrain.get();
		float cutEnd = distant.isCut(part) ? cutEnd() : 0;
		if (part == distant.terrain) {
			var ways = new FarTerrain.Ways(programs(distant, part, distant.plants, true),
					programs(distant, distant.terrainDepth, distant.plantsDepth, distant.terrainPixels != null),
					programs(distant, distant.terrainPixels, distant.plantsPixels, true));
			terrain.drawVisible(ways, world.view, world.distance.projection, world.camera(), distant.depth(), pipeline.width(),
					pipeline.height(), false, pipeline.shift());
		} else if (distant.isShadow()) {
			terrain.drawForLight(bind, world.shadowView, world.shadowProjection, world.camera(), light(distant),
					cutEnd);
		} else {
			terrain.drawAll(bind, world.view, distant.projection(part), world.camera(), cutEnd);
		}
	}

	/** Only where loaded chunks throw shadows, the player can compare them with those on far water. See docs/proof/horizon.md, 10 */
	private static float cutEnd() {
		return (Minecraft.getInstance().options.getEffectiveRenderDistance() + 2) * SectionPos.SECTION_SIZE;
	}

	private static FarLight light(DistantTerrain distant) {
		var world = distant.pipeline.world;
		var passes = distant.pipeline.terrain;
		boolean isAnyShadowInView = !passes.everyShadow() && passes.closeReach() == 0;
		return new FarLight(world.shadowView, LightView.map(world.shadowProjection, world.shadowView),
				isAnyShadowInView ? world.distance.everything(world.projection).mul(world.view) : null, distant.shadowReach());
	}

	/** @return projection times view for the water, with what the pack does after that if it is known */
	private static Matrix4f seen(Pipeline pipeline) {
		var matrix = new Matrix4f(pipeline.distant.projection(pipeline.distant.water)).mul(pipeline.world.view);
		var shift = pipeline.shift();
		return shift == null ? matrix : matrix.translateLocal(shift.x, shift.y, 0);
	}

	private static FarTerrain.Programs programs(DistantTerrain distant, DistantTerrain.Part solid, DistantTerrain.Part plants,
			boolean hasColors) {
		return solid == null ? null : new FarTerrain.Programs(binding(distant, solid), binding(distant, plants), hasColors);
	}

	private static IntSupplier binding(DistantTerrain distant, DistantTerrain.Part part) {
		return part == null ? null : () -> {
			if (part == distant.plants || part == distant.plantsDepth) {
				// They can be seen from behind as well
				RenderSystem.disableCull();
			} else {
				RenderSystem.enableCull();
			}
			use(distant, part);
			return part.id();
		};
	}

	/** Binds a program with everything it needs. */
	static void use(DistantTerrain distant, DistantTerrain.Part part) {
		try {
			distant.use(part);
		} catch (RuntimeException broken) {
			Distance.giveUp(broken);
		}
	}

	/** Draws what {@link Horizon} has, for the picture or for the light. If something about that is broken, the pack goes on without it. */
	static void drawHorizon(DistantTerrain distant, boolean isOpaque) {
		var part = distant.isDrawn() ? distant.part(!isOpaque) : null;
		if (part == null || Horizon.current() == null) {
			return;
		}
		try {
			if (!list(distant, part, isOpaque)) {
				return;
			}
			draw(distant, part, isOpaque);
		} catch (RuntimeException broken) {
			Distance.giveUp(broken);
		}
		distant.end();
	}

	/** @return whether there is anything to draw */
	private static boolean list(DistantTerrain distant, DistantTerrain.Part part, boolean isOpaque) {
		var world = distant.pipeline.world;
		// The graphics card finds out by itself which solid faces are in the picture
		var frustum = distant.isShadow() ? LightView.map(world.shadowProjection, world.shadowView)
				: isOpaque ? null : new FrustumIntersection(seen(distant.pipeline), false);
		var layer = !isOpaque ? Layer.CLEAR : part == distant.terrain && distant.plants != null ? Layer.OPAQUE : Layer.SOLID;
		var horizon = Horizon.current();
		return distant.isShadow() ? horizon.listForShadow(layer, frustum, world.camera(), distant.pipeline.terrain.shadowReach())
				: horizon.listForPack(layer, frustum, world.camera(), DistantTerrain.isShared(part));
	}
}
