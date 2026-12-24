package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL11C.GL_LEQUAL;
import static org.lwjgl.opengl.GL11C.GL_ONE;
import static org.lwjgl.opengl.GL11C.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.horizon.Horizon;
import java.util.function.IntSupplier;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/** Draws far terrain with the programs of a pack, wherever it comes from. */
final class DistantDraws {
	private DistantDraws() {}

	/** Draws what is listed in {@link FarTerrain}. */
	static void draw(DistantTerrain distant, DistantTerrain.Part part, boolean isOpaque) {
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL_LEQUAL);
		if (isOpaque) {
			RenderSystem.disableBlend();
		} else {
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
		}
		var pipeline = distant.pipeline;
		var world = pipeline.world;
		IntSupplier bind = () -> {
			RenderSystem.enableCull();
			use(distant, part);
			return part.id();
		};
		var terrain = FarTerrain.get();
		if (part == distant.terrain) {
			terrain.drawVisible(bind, world.view, world.distance.projection, world.camera(), distant.depth(), pipeline.width(),
					pipeline.height(), false);
		} else if (distant.isShadow()) {
			terrain.drawAll(bind, world.shadowView, world.shadowProjection, world.camera());
		} else {
			terrain.drawAll(bind, world.view, world.distance.projection, world.camera());
		}
	}

	/** Binds a program with everything it needs. */
	static void use(DistantTerrain distant, DistantTerrain.Part part) {
		try {
			distant.use(part);
		} catch (RuntimeException broken) {
			Distance.giveUp(broken);
		}
	}

	/** Draws what {@link Horizon} has, for the picture or for the light. */
	static void drawHorizon(DistantTerrain distant, boolean isOpaque) {
		var part = distant.isDrawn() ? distant.part(!isOpaque) : null;
		if (part == null || Horizon.current() == null) {
			return;
		}
		var world = distant.pipeline.world;
		var frustum = distant.isShadow() ? null : new FrustumIntersection(new Matrix4f(world.distance.projection).mul(world.view), false);
		if (Horizon.current().listForPack(isOpaque, frustum, world.camera())) {
			draw(distant, part, isOpaque);
			distant.end();
		}
	}
}
