package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.DepthSeam;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shaders.DistantInputs;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How far there is terrain beyond the render distance, for the uniforms that begin with "dh". Works without any as well.
 *
 * <p>The meaning of the values is that of Iris (DHCompat, DHCompatInternal, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Distance {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** What Iris says while there is nothing far away. */
	private static final float NOTHING = 0.01F;
	/** How much further the terrain may go than Distant Horizons says. */
	private static final int MARGIN_BLOCKS = 512;
	/** Null until somebody asks. */
	private static Boolean isUsable;
	/** Whether the far terrain is left out after an error, until the pack is loaded again. */
	static boolean isGivenUp;

	// All in blocks. The reach is how far there is any terrain.
	float near = NOTHING;
	float far = NOTHING;
	int reach;
	/** Whether the pack has programs for far terrain. */
	boolean isKnownToPack;
	/** Whether it has none, but draws it with those for the terrain nearby. See docs/proof/horizon.md, 10 */
	boolean isTakenForNear;
	final Matrix4f projection = new Matrix4f();
	final Matrix4f previousProjection = new Matrix4f();

	/** Whether something draws far terrain, ourselves or Distant Horizons if it is there and understands us. */
	static boolean isDrawn() {
		return !isGivenUp && (isOwn() || isLoaded() && DistantHorizons.isDrawing());
	}

	/** Whether the pack gets it from {@link Horizon}, if there is any in this world. */
	static boolean isOwn() {
		return Horizon.isOn() && Settings.get().shadesHorizon;
	}

	/** Whether {@link DistantHorizons} may be used. */
	static boolean isLoaded() {
		if (isUsable == null) {
			isUsable = Platform.isLoaded("distanthorizons") && isKnown();
		}
		return isUsable;
	}

	/** Whether Distant Horizons is there, but speaks another language than we do. */
	static boolean isUnknown() {
		return Platform.isLoaded("distanthorizons") && !isLoaded();
	}

	private static boolean isKnown() {
		boolean isKnown = false;
		try {
			isKnown = DistantHorizons.isKnown();
		} catch (LinkageError old) {
			LOG.debug("Distant Horizons lacks something", old);
		}
		if (!isKnown) {
			LOG.warn("Shader packs cannot draw the terrain of this version of Distant Horizons, 3.4.1 and 3.5.0 work");
		}
		return isKnown;
	}

	/**
	 * The pack goes on without the far terrain, it is loaded again for that.
	 * @return false if that cannot be what is broken
	 */
	static boolean giveUp(Exception broken) {
		if (!isDrawn()) {
			return false;
		}
		isGivenUp = true;
		LOG.error("The shader pack cannot draw far terrain, going on without it", broken);
		return true;
	}

	/**
	 * Some packs do not ask where the depth of Distant Horizons begins, but take it for that of the game times 256 (Sildur's Vibrant). Then
	 * their fog is only right if it begins at 12.8 blocks, which is possible as long as nothing of it is that near.
	 */
	private float ownNear(Matrix4f game) {
		if (isTakenForNear || Horizon.current() == null) {
			return DistantInputs.NEAR;
		}
		float usual = 256 * DepthSeam.NEAR_OF_MINECRAFT;
		// In a corner of the picture everything is that much further away than it is in front
		double corner = Math.sqrt(1 + 1 / (game.m00() * game.m00()) + 1 / (game.m11() * game.m11()));
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
		return Horizon.current().leavesOut(camera, (int) Math.ceil(usual * corner / 16)) ? usual : DistantInputs.NEAR;
	}

	/** Whether the pack draws what {@link Horizon} has. */
	boolean drawsHorizon() {
		return (isKnownToPack || isTakenForNear) && isOwn();
	}

	/** Whether the pack does so without knowing, so that everything has to look as if the render distance were larger. */
	boolean takesHorizonForNear() {
		return isTakenForNear && isOwn() && Horizon.current() != null;
	}

	private static int nearby() {
		return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
	}

	/** Until where there is anything if we draw far terrain ourselves, in blocks. */
	private static int ownReach() {
		return Math.max(Horizon.reach(), nearby());
	}

	/** @return where the picture of the pack ends, in blocks. Its fog has to be behind everything that it does not know about */
	int end() {
		if (Horizon.current() == null || isKnownToPack && isOwn()) {
			return nearby();
		}
		return takesHorizonForNear() ? hazyReach(ownReach(), Settings.get().horizonHaze) : ownReach();
	}

	/** @return where the depth of the game has to end for this pack, in blocks */
	float endOfDepth() {
		return endOfDepth(end(), takesHorizonForNear() ? ownReach() : 0);
	}

	/**
	 * Some packs do not ask the projection, but know that Minecraft has four times the render distance there (Shrimple, Bliss).
	 *
	 * @param end what the pack knows as "far"
	 * @param reach until where there is terrain with that depth
	 */
	static float endOfDepth(int end, int reach) {
		return Math.max(4F * end, reach > 0 ? endOfDepth(reach) : 0);
	}

	/** Up to the corners. */
	private static float endOfDepth(int reach) {
		return (float) ((reach + MARGIN_BLOCKS) * Math.sqrt(2));
	}

	/**
	 * Packs hide the end of far terrain behind one more haze, which is as far away as that.
	 *
	 * @param haze in percent
	 * @return in blocks
	 */
	int hazyReach(int haze) {
		return isDrawn() ? hazyReach(reach, haze) : reach;
	}

	private static int hazyReach(int reach, int haze) {
		return haze >= 100 ? reach : reach * 100 / Math.max(haze, 10);
	}

	/** At the start of each picture. */
	void begin(float partialTick, Matrix4f game) {
		if (isDrawn() && isOwn()) {
			lookFar(ownNear(game), ownReach(), game);
		} else if (isDrawn()) {
			lookFar(DistantHorizons.near(partialTick), DistantHorizons.chunks() * 16, game);
		} else {
			previousProjection.set(projection);
			near = far = NOTHING;
			reach = Minecraft.getInstance().options.getEffectiveRenderDistance();
			projection.set(game);
		}
	}

	/** @param game a perspective, only its planes are changed */
	void lookFar(float near, int reach, Matrix4f game) {
		this.near = near;
		this.reach = reach;
		far = endOfDepth(reach);
		previousProjection.set(projection);
		lookBetween(near, far, projection.set(game));
	}

	private static Matrix4f lookBetween(float near, float far, Matrix4f projection) {
		return projection.m22((far + near) / (near - far)).m32(2 * far * near / (near - far));
	}

	/** @return a projection that shows what is nearby and all far terrain */
	Matrix4f everything(Matrix4f game) {
		return lookBetween(DepthSeam.NEAR_OF_MINECRAFT, far, new Matrix4f(game));
	}
}
