package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.platform.Platform;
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
	/** Where our own far terrain begins, in blocks. */
	private static final float OWN_NEAR = 4;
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

	private static boolean isKnown() {
		boolean isKnown = false;
		try {
			isKnown = DistantHorizons.isKnown();
		} catch (LinkageError old) {
			LOG.debug("Distant Horizons lacks something", old);
		}
		if (!isKnown) {
			LOG.warn("Shader packs cannot draw the terrain of this version of Distant Horizons, 3.4.1 for 1.21.1 works");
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

	/** Whether the pack draws what {@link Horizon} has. */
	boolean drawsHorizon() {
		return isKnownToPack && isOwn();
	}

	/** @return where the picture of the pack ends, in blocks. Its fog has to be behind everything that somebody else draws there */
	int end() {
		int nearby = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
		return Horizon.current() == null || drawsHorizon() ? nearby : Math.max(nearby, Horizon.reach());
	}

	/**
	 * Packs hide the end of far terrain behind one more haze, which is as far away as that.
	 *
	 * @param haze in percent
	 * @return in blocks
	 */
	int hazyReach(int haze) {
		return haze >= 100 || !isDrawn() ? reach : reach * 100 / Math.max(haze, 10);
	}

	/** At the start of each picture. */
	void begin(float partialTick, Matrix4f game) {
		if (isDrawn() && isOwn()) {
			lookFar(OWN_NEAR, Math.max(Horizon.reach(), Minecraft.getInstance().options.getEffectiveRenderDistance() * 16), game);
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
		// Up to the corners
		far = (float) ((reach + MARGIN_BLOCKS) * Math.sqrt(2));
		previousProjection.set(projection);
		projection.set(game).m22((far + near) / (near - far)).m32(2 * far * near / (near - far));
	}
}
