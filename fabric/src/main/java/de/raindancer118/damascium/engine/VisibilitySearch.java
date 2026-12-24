package de.raindancer118.damascium.engine;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps up to date what {@link Reach} says about the sections around the camera. It searches in the background and the last result stays in
 * use meanwhile, unless something could be missing in the picture. Then the frame waits for the search.
 */
final class VisibilitySearch {
	private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(job -> {
		var thread = new Thread(job, "Damascium search");
		thread.setDaemon(true);
		return thread;
	});

	private final Reach reach;
	private final int distance;
	private final boolean everywhere;
	private int cameraX;
	private int cameraY;
	private int cameraZ;
	private boolean cull;
	private ShadowLight light;
	private Reach.Result result;
	private CompletableFuture<Reach.Result> running;
	private boolean isStale = true;
	private boolean isUrgent;

	/** @param everywhere whether everything with a connection to the sky counts, whatever the camera sees */
	VisibilitySearch(Grid grid, boolean everywhere) {
		reach = new Reach(grid);
		distance = grid.distance;
		this.everywhere = everywhere;
	}

	/** @return what the last search has found, null before the first one */
	Reach.Result result() {
		return result;
	}

	/** Other sections may be visible now. */
	void changed() {
		isStale = true;
	}

	/** The same, but more is visible through something that was in the picture already. That must not come a frame late. */
	void changedInPicture() {
		isStale = true;
		isUrgent = true;
	}

	/** The camera is in this section now. */
	void lookFrom(int x, int y, int z, boolean cull) {
		cameraX = x;
		cameraY = y;
		cameraZ = z;
		this.cull = cull;
		isStale = true;
		isUrgent |= !cull;
	}

	/** @param now what throws shadows, or null */
	void followLight(ShadowLight now) {
		if (light == null ? now != null : light.isOld(now)) {
			light = now;
			isStale = true;
			isUrgent |= result != null && result.light() != null && !result.light().holdsFor(now);
		}
	}

	/** @return whether the search also looks for what throws shadows */
	boolean followsLight() {
		return light != null;
	}

	/**
	 * @param mayBegin whether there is any use in a first search
	 * @return whether there is a new result
	 */
	boolean update(Vec3 camera, boolean mayBegin) {
		if (result != null && !result.holdsFor(camera)) {
			changedInPicture();
		}
		boolean isNew = false;
		if (running != null && (isUrgent || running.isDone())) {
			finish();
			isNew = true;
			if (!result.holdsFor(camera)) {
				// It was for where the camera has been in the meantime
				changedInPicture();
			}
		}
		if (!isStale || running != null || result == null && !mayBegin) {
			return isNew;
		}
		start();
		if (isUrgent) {
			isUrgent = false;
			finish();
			isNew = true;
		}
		return isNew;
	}

	private void start() {
		int x = cameraX;
		int y = cameraY;
		int z = cameraZ;
		boolean cull = this.cull;
		var light = this.light;
		running = CompletableFuture.supplyAsync(() -> reach.find(x, y, z, cull, everywhere, light,
				(columnX, columnZ) -> ChunkTrackingView.isInViewDistance(x, z, distance, columnX, columnZ)), THREAD);
		isStale = false;
	}

	private void finish() {
		result = running.join();
		running = null;
	}

	/** @return whether the result is about everything as it is now */
	boolean isDone() {
		return result != null && running == null && !isStale;
	}
}
