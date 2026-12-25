package de.raindancer118.damascium.helpers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** A camera that leaves the head of the player to take pictures, while the player stays where they are. */
public final class PhotoCamera {
	/** Blocks per second. */
	private static final double SPEED = 8;
	/** Minecraft's own view from behind has the same, and nobody on a server should see more than with that. */
	private static final double REACH_AMONG_OTHERS = 4;
	/** That view also looks for walls from so far beside its middle, because the corners of the picture are beside it as well. */
	private static final double BESIDE = 0.1;
	/** As close as this to the eyes, the inside of the head would be all there is to see. */
	private static final double INSIDE = 1.2;
	private static final int FEWEST_DEGREES = 5;
	private static final int MOST_DEGREES = 110;
	private static final int TICKS_PER_DAY = 24_000;

	private static PhotoCamera active;

	private final ClientLevel level;
	private final Entity player;
	private final Vec3 eyes;
	private final double reach;
	private final boolean isAlone;
	private final long timeBefore;
	private Vec3 place;
	private float yaw;
	private float pitch;
	/** To the side, in degrees. */
	private int tilt;
	/** Field of view from the lower edge to the upper one. */
	private int degrees;
	/** Of the day, only for this picture. -1 to leave it as it is. */
	private long time = -1;

	private PhotoCamera(Minecraft game) {
		level = game.level;
		player = game.getCameraEntity();
		var camera = game.gameRenderer.getMainCamera();
		eyes = player.getEyePosition(camera.getPartialTickTime());
		place = camera.getPosition();
		yaw = camera.getYRot();
		pitch = camera.getXRot();
		degrees = Math.min(game.options.fov().get(), MOST_DEGREES);
		timeBefore = level.getDayTime();
		isAlone = isAlone(game);
		reach = isAlone ? 16 * game.options.getEffectiveRenderDistance() : REACH_AMONG_OTHERS;
	}

	/** @return whether nobody else plays in this world */
	private static boolean isAlone(Minecraft game) {
		var server = game.getSingleplayerServer();
		return server != null && !server.isPublished();
	}

	/** Begins where the view of the player is. */
	public static PhotoCamera open(Minecraft game) {
		active = new PhotoCamera(game);
		return active;
	}

	/** Gives the view back to the player. */
	public void close() {
		active = null;
		if (time >= 0) {
			level.getLevelData().setDayTime(timeBefore);
		}
	}

	/** @return null as long as the player looks through their own eyes */
	public static PhotoCamera active() {
		return active;
	}

	public Vec3 place() {
		return place;
	}

	/** @return whether it is so far away from the eyes of the player that they belong into the picture */
	public boolean seesPlayer() {
		return place.distanceToSqr(eyes) > INSIDE * INSIDE;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	public int tilt() {
		return tilt;
	}

	public void tilt(int degrees) {
		tilt = degrees;
	}

	public int degrees() {
		return degrees;
	}

	public void degrees(int wanted) {
		degrees = Math.clamp(wanted, FEWEST_DEGREES, MOST_DEGREES);
	}

	/** @return minutes since midnight */
	public int minutes() {
		return minutesOf(time >= 0 ? time : timeBefore);
	}

	/** Moves the sun, but nothing else. */
	public void minutes(int minutes) {
		// The day of the moon stays the same
		time = timeBefore - Math.floorMod(timeBefore, TICKS_PER_DAY) + ticksOf(minutes);
		keepTime();
	}

	/** A server says once a second what time it really is. */
	public void keepTime() {
		if (time >= 0) {
			level.getLevelData().setDayTime(time);
		}
	}

	/** The day of Minecraft begins at six in the morning. */
	static int minutesOf(long ticks) {
		return Math.floorMod((int) (Math.floorMod(ticks, TICKS_PER_DAY) * 60L / 1000) + 6 * 60, 24 * 60);
	}

	static int ticksOf(int minutes) {
		return Math.floorMod(Math.ceilDiv((minutes - 6 * 60) * 1000, 60), TICKS_PER_DAY);
	}

	public void turn(double right, double down) {
		// What is up in the picture may be tilted
		double angle = Math.toRadians(tilt);
		yaw += (float) (right * Math.cos(angle) - down * Math.sin(angle));
		pitch = Mth.clamp((float) (pitch + down * Math.cos(angle) + right * Math.sin(angle)), -90, 90);
	}

	/**
	 * Flies on, as fast as in creative mode.
	 *
	 * @param forward 1 to go there, -1 for the other way, like {@code left} and {@code up}
	 */
	public void move(int forward, int left, int up, boolean isFast, double seconds) {
		if (forward == 0 && left == 0 && up == 0) {
			return;
		}
		var way = new Vector3d(left, 0, forward).rotateX(Math.toRadians(pitch)).rotateY(-Math.toRadians(yaw)).add(0, up, 0);
		if (way.lengthSquared() == 0) {
			return;
		}
		way.normalize(SPEED * (isFast ? 4 : 1) * seconds);
		place = allowed(place.add(way.x, way.y, way.z));
	}

	private Vec3 allowed(Vec3 wanted) {
		var way = wanted.subtract(eyes);
		if (way.length() > reach) {
			way = way.scale(reach / way.length());
		}
		return eyes.add(isAlone ? way : way.scale(freeShare(way)));
	}

	/** @return how much of the way there is no wall */
	private double freeShare(Vec3 way) {
		double share = 1;
		for (int corner = 0; corner < 8; corner++) {
			var from = eyes.add((corner & 1) == 0 ? BESIDE : -BESIDE, (corner & 2) == 0 ? BESIDE : -BESIDE,
					(corner & 4) == 0 ? BESIDE : -BESIDE);
			var hit = level.clip(new ClipContext(from, from.add(way), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			share = Math.min(share, hit.getLocation().distanceTo(from) / Math.max(way.length(), 1e-6));
		}
		return share;
	}

	/** Tilts a rotation that Minecraft has made for {@link #yaw} and {@link #pitch}. */
	public void tilt(Quaternionf rotation) {
		rotation.rotateZ((float) -Math.toRadians(tilt));
	}
}
