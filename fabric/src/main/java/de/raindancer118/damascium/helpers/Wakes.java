package de.raindancer118.damascium.helpers;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Where something has just moved through the surface of the water. The sea glows there at night. */
public final class Wakes {
	/** As many as mirror.glsl takes. */
	public static final int MOST = 24;
	private static final double REACH = 48;
	private static final double LEAST_SPEED = 0.04;
	/** In blocks, between two places of the same wake. */
	private static final double STEP = 0.7;
	/** In ticks. */
	private static final int LASTING = 50;

	private record Wake(Vec3 at, long since) {}

	private static final Deque<Wake> WAKES = new ArrayDeque<>();
	/** Four numbers each: where from the camera, and how much light is left. */
	private static final float[] PLACES = new float[4 * MOST];
	private static long now;

	private Wakes() {}

	/** Once per tick. */
	public static void tick(ClientLevel level, Vec3 viewer) {
		now = level.getGameTime();
		while (!WAKES.isEmpty() && isGone(WAKES.peekFirst())) {
			WAKES.removeFirst();
		}
		for (var entity : level.entitiesForRendering()) {
			if (entity.distanceToSqr(viewer) < REACH * REACH && isStirring(entity)) {
				leave(new Vec3(entity.getX(), entity.getY() + entity.getFluidHeight(FluidTags.WATER), entity.getZ()));
			}
		}
	}

	private static boolean isGone(Wake wake) {
		return now - wake.since > LASTING || now < wake.since;
	}

	/** Whoever is invisible must not be given away by the sea. */
	private static boolean isStirring(Entity entity) {
		return entity.isInWater() && !entity.isUnderWater() && !entity.isSpectator() && !entity.isInvisible()
				&& Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo) > LEAST_SPEED;
	}

	/** The latest ones of a wake lie close together, and the oldest make room. */
	private static void leave(Vec3 at) {
		for (var wake : WAKES) {
			if (wake.at.distanceToSqr(at) < STEP * STEP) {
				return;
			}
		}
		if (WAKES.size() == MOST) {
			WAKES.removeFirst();
		}
		WAKES.addLast(new Wake(at, now));
	}

	public static void clear() {
		WAKES.clear();
	}

	/** @return how many of {@link #places} are filled */
	public static int place(Vec3 camera, float partialTick) {
		int at = 0;
		for (var wake : WAKES) {
			PLACES[at++] = (float) (wake.at.x - camera.x);
			PLACES[at++] = (float) (wake.at.y - camera.y);
			PLACES[at++] = (float) (wake.at.z - camera.z);
			PLACES[at++] = left(now - wake.since + partialTick);
		}
		return at / 4;
	}

	/** @return how much light is left after so many ticks. It comes a bit after the wave */
	static float left(float ticks) {
		return Math.clamp(ticks / 3, 0, 1) * Math.max(0, 1 - ticks / LASTING);
	}

	public static float[] places() {
		return PLACES;
	}
}
