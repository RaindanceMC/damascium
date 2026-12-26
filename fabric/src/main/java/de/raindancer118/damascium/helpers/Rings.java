package de.raindancer118.damascium.helpers;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Where something has just fallen into water. Shader packs let rings run away from there, see docs/PACKS.md. Only for the render thread.
 */
public final class Rings {
	/** Each has room for four rings. */
	public static final int MATRICES = 2;
	private static final int MOST = 4 * MATRICES;
	private static final int NUMBERS = 4;
	private static final double REACH = 48;
	private static final int TICKS_PER_SECOND = 20;
	/** In ticks. */
	private static final int LASTING = 6 * TICKS_PER_SECOND;
	/** Whatever bobs up and down in the water does not fall in again each time. */
	private static final int LEAST_PAUSE = 12;
	private static final double SAME_PLACE = 0.6;

	private record Ring(double x, double z, long since, float strength) {
		private static final Ring NONE = new Ring(0, 0, Long.MIN_VALUE / 2, 0);

		boolean isThere(long now) {
			return now >= since && now - since < LASTING;
		}
	}

	private static final Ring[] RINGS = new Ring[MOST];
	/** The oldest one makes room. */
	private static int next;
	/** Rings stay in their world. */
	private static Level last;

	static {
		clear();
	}

	private Rings() {}

	static void clear() {
		Arrays.fill(RINGS, Ring.NONE);
		next = 0;
	}

	/** Whoever is invisible must not be given away. In an own world the server asks too, from its thread. */
	public static void fallsIn(Entity entity) {
		if (!entity.level().isClientSide) {
			return;
		}
		var level = level();
		var camera = Minecraft.getInstance().getCameraEntity();
		if (entity.level() != level || camera == null || entity.isInvisible() || entity.isSpectator()
				|| entity.distanceToSqr(camera) > REACH * REACH) {
			return;
		}
		add(entity.getX(), entity.getZ(), level.getGameTime(), strength(entity.getDeltaMovement(), entity.getBbWidth()));
	}

	private static Level level() {
		var level = Minecraft.getInstance().level;
		if (level != last) {
			last = level;
			clear();
		}
		return level;
	}

	static void add(double x, double z, long now, float strength) {
		for (var ring : RINGS) {
			if (now - ring.since < LEAST_PAUSE && Math.hypot(ring.x - x, ring.z - z) < SAME_PLACE) {
				return;
			}
		}
		RINGS[next] = new Ring(x, z, now, strength);
		next = (next + 1) % MOST;
	}

	/** @return about 0.5 for a seed that is dropped, and 1.5 for a jump from a cliff */
	static float strength(Vec3 speed, float width) {
		return (float) Math.clamp(0.35 + 0.6 * Math.abs(speed.y) + 0.25 * speed.horizontalDistance() + 0.3 * width, 0.4, 1.5);
	}

	/**
	 * @param matrix which four of them
	 * @param to gets for each where it is along x and z from the camera, how many seconds ago that was, and how hard. All 0 for none
	 */
	public static void fill(int matrix, Vec3 camera, float partialTick, float[] to) {
		var level = level();
		fill(matrix, camera, level == null ? 0 : level.getGameTime(), partialTick, to);
	}

	static void fill(int matrix, Vec3 camera, long now, float partialTick, float[] to) {
		Arrays.fill(to, 0);
		for (int i = 0; i < NUMBERS; i++) {
			var ring = RINGS[NUMBERS * matrix + i];
			if (ring.isThere(now)) {
				to[NUMBERS * i] = (float) (ring.x - camera.x);
				to[NUMBERS * i + 1] = (float) (ring.z - camera.z);
				to[NUMBERS * i + 2] = (now - ring.since + partialTick) / TICKS_PER_SECOND;
				to[NUMBERS * i + 3] = ring.strength;
			}
		}
	}
}
