package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.platform.Platform;
import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Compiles the programs that draw the world while the player is still in the menus, or waits for a world. The driver takes some
 * milliseconds for each, many more if it has never seen them, and whoever opens a world would wait for all of them at once. {@link Program}
 * keeps them from then on. See docs/proof/start.md, theorem 14.
 */
final class ProgramPreparation {
	private final boolean hasPack;
	private final int pages;
	private final Queue<Runnable> steps = new ArrayDeque<>();

	/**
	 * @param hasPack whether a shader pack is going to paint the terrain. It brings its own programs for that
	 * @param pages see {@link CornerViews#pages}
	 */
	ProgramPreparation(boolean hasPack, int pages) {
		this.hasPack = hasPack;
		this.pages = pages;
		steps.add(Clouds::program);
		if (GpuFeatures.OLD) {
			steps.add(Engine::isSupported);
		} else {
			steps.add(AnimatedTextures::program);
			steps.addAll(ComputeRenderer.preparation(hasPack, pages));
			if (Horizon.isOn() || hasPack && Platform.isLoaded("distanthorizons") && FarTerrain.isPossible()) {
				steps.addAll(FarTerrain.preparation());
				steps.addAll(DepthSeam.preparation());
			}
			if (Horizon.isOn() && !hasPack) {
				steps.addAll(FarPainter.preparation());
			}
		}
		if (GpuFeatures.INSTANCES && !hasPack) {
			steps.add(Rain::program);
		}
	}

	boolean isFor(boolean hasPack, int pages) {
		return this.hasPack == hasPack && this.pages == pages;
	}

	/** Compiles up to three programs. */
	void advance() {
		var step = steps.poll();
		if (step != null) {
			step.run();
		}
	}
}
