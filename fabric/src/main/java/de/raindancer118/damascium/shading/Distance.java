package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.platform.Platform;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How far Distant Horizons sees, for the uniforms that begin with "dh". Works without the mod as well.
 *
 * <p>The meaning of the values is that of Iris (DHCompat, DHCompatInternal, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Distance {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** What Iris says while there is nothing far away */
	private static final float NOTHING = 0.01F;
	private static final int MARGIN = 512;
	/** Null until somebody asks */
	private static Boolean isUsable;
	/** After an error, until the pack is loaded again */
	static boolean isGivenUp;

	float near = NOTHING;
	float far = NOTHING;
	/** In blocks */
	int reach;
	final Matrix4f projection = new Matrix4f();
	final Matrix4f previousProjection = new Matrix4f();

	/** Whether Distant Horizons is there, understands us and draws */
	static boolean isDrawn() {
		return !isGivenUp && isLoaded() && DistantHorizons.isDrawing();
	}

	/** Whether {@link DistantHorizons} may be used */
	static boolean isLoaded() {
		if (isUsable == null) {
			isUsable = false;
			if (Platform.isLoaded("distanthorizons")) {
				try {
					isUsable = DistantHorizons.isKnown();
				} catch (LinkageError old) {
					LOG.debug("Distant Horizons lacks something", old);
				}
				if (!isUsable) {
					LOG.warn("Shader packs cannot draw the terrain of this version of Distant Horizons, 3.4.1 for 1.21.1 works");
				}
			}
		}
		return isUsable;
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
		LOG.error("The shader pack cannot draw the terrain of Distant Horizons, going on without it", broken);
		return true;
	}

	/** At the start of each picture */
	void begin(float partialTick, Matrix4f game) {
		if (isDrawn()) {
			look(DistantHorizons.near(partialTick), DistantHorizons.chunks() * 16, game);
		} else {
			previousProjection.set(projection);
			near = far = NOTHING;
			reach = Minecraft.getInstance().options.getEffectiveRenderDistance();
			projection.set(game);
		}
	}

	/** @param game a perspective, only its planes are changed */
	void look(float near, int reach, Matrix4f game) {
		this.near = near;
		this.reach = reach;
		// Up to the corners
		far = (float) ((reach + MARGIN) * Math.sqrt(2));
		previousProjection.set(projection);
		projection.set(game).m22((far + near) / (near - far)).m32(2 * far * near / (near - far));
	}
}
