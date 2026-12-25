package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The head of the player leans into turns, gives way after a fall and moves with the breath. Only the camera does, so whatever is hit stays
 * the same.
 *
 * <p>What is in the middle of the picture stays there as well: leaning turns the picture around it, and when the head goes down or up, the
 * view turns just as far as it takes to look at the same place, like eyes do.
 */
public final class CameraMotion {
	/** In degrees, for turning and for walking sideways. */
	private static final double MOST_OF_TURNING = 2.2;
	private static final double MOST_OF_WALKING = 1.4;
	/** So many degrees behind the view, about 200 degrees in a second, and so many blocks in a tick give three quarters of that. */
	private static final double USUAL_TURN = 26;
	private static final double USUAL_WALK = 0.2;
	private static final double TURN_SECONDS = 0.13;
	private static final double LEAN_PACE = 10;
	/** Back to nothing when a menu opens. */
	private static final double MENU_PACE = 25;

	/** In blocks. */
	private static final double DEEPEST_LANDING = 0.17;
	private static final double LANDING_PACE = 11;
	/** In blocks per tick: nobody falls slower after a jump on even ground, and nothing falls faster than the last one. */
	private static final double JUMP = 0.46;
	private static final double HARD = 0.55;
	private static final double FASTEST = 4;

	private static final double DEEPEST_BREATH = 0.018;
	private static final double BREATH_SECONDS = 4.4;
	/**
	 * Half a pixel for what is at the feet. In between the view stays the same, and whatever is known about it does not have to be found
	 * anew.
	 */
	private static final double BREATH_STEP = 1 / 1024.0;
	/** The body calms down for so long before the breath can be seen. */
	private static final double REST_SECONDS = 1.2;
	private static final double BREATH_COMES = 0.7;
	private static final double BREATH_GOES = 6;
	private static final double STANDING = 0.003;

	private static final double STEP_SECONDS = 1 / 250.0;
	private static final double LONGEST_FRAME = 0.1;
	private static final double FARTHEST_LOOK = 64;
	private static final double NEAREST = 0.1;
	/** A larger step in the distance, as one over blocks, is the edge of something. */
	private static final double EDGE = 0.1;
	private static final double EDGE_SECONDS = 0.05;

	private static final CameraMotion HEAD = new CameraMotion();
	private static Entity owner;
	private static long last;
	private static float lastYaw;
	private static int lastTick;
	private static boolean wasOnGround;
	private static double fallSpeed;
	private static double farNearness;

	/** How far the view has got ahead of something that follows it. */
	private double ahead;
	private final Spring lean = new Spring();
	private final Spring landing = new Spring();
	private double stillFor;
	private final Spring breath = new Spring();
	private double breathTime;
	/** One over the distance of what is in the middle of the picture. */
	private double nearness;
	private double edge;

	CameraMotion() {}

	/**
	 * To be called once in each picture, when Minecraft has placed the camera.
	 *
	 * @return whether the camera is somewhere else than Minecraft has put it
	 */
	public static boolean next(Camera camera, Entity entity) {
		var settings = Settings.get();
		var game = Minecraft.getInstance();
		if (Preview.isDrawing()) {
			return false;
		}
		if (settings.cameraLean == 0 && settings.softLanding == 0 && settings.idleBreath == 0 || camera.isDetached()
				|| !(entity instanceof Player player) || entity != game.player || player.isSleeping()) {
			owner = null;
			return false;
		}
		long time = System.nanoTime();
		if (owner != entity) {
			follow(entity, camera.getYRot(), time);
		}
		double seconds = Math.min((time - last) / 1e9, LONGEST_FRAME);
		last = time;
		double turned = Mth.wrapDegrees(camera.getYRot() - lastYaw);
		lastYaw = camera.getYRot();
		boolean isCalm = game.screen != null || player.isScoping();
		if (entity.tickCount != lastTick) {
			lastTick = entity.tickCount;
			tick(player, settings.softLanding / 100.0);
			farNearness = HEAD.isLower() ? farNearness(camera, entity) : 0;
		}
		double toTheRight = player.isPassenger() ? 0
				: -(entity.getX() - entity.xo) * camera.getLeftVector().x - (entity.getZ() - entity.zo) * camera.getLeftVector().z;
		HEAD.lean(isCalm ? 0 : turned, isCalm ? 0 : toTheRight, settings.cameraLean / 100.0, isCalm ? MENU_PACE : LEAN_PACE, seconds);
		HEAD.settle(isCalm ? MENU_PACE : LANDING_PACE, seconds);
		boolean isResting = !isCalm && player.onGround() && !player.isUsingItem() && !player.swinging
				&& Math.abs(entity.getX() - entity.xo) + Math.abs(entity.getZ() - entity.zo) < STANDING;
		HEAD.breathe(isResting ? settings.idleBreath / 100.0 : 0, isCalm ? MENU_PACE : 0, seconds);
		if (HEAD.isLower()) {
			var hit = game.hitResult;
			boolean isNear = hit != null && hit.getType() != HitResult.Type.MISS;
			HEAD.look(isNear ? nearness(hit, camera.getPosition()) : farNearness, seconds);
		}
		return HEAD.isLower() || !HEAD.lean.rests();
	}

	/** The player is gone, and with them the world. */
	public static void forget() {
		owner = null;
	}

	/** Begins with the head at rest. */
	private static void follow(Entity entity, float yaw, long time) {
		owner = entity;
		HEAD.stop();
		last = time;
		lastYaw = yaw;
		lastTick = entity.tickCount;
		wasOnGround = true;
		fallSpeed = 0;
	}

	/** Finds out whether the player has come down somewhere. */
	private static void tick(Player player, double strength) {
		boolean isOnGround = player.onGround();
		if (isOnGround && !wasOnGround && !player.isInWater() && !player.isPassenger()) {
			HEAD.land(fallSpeed, strength);
		}
		wasOnGround = isOnGround;
		fallSpeed = isOnGround ? 0 : player.yo - player.getY();
	}

	/** Minecraft only looks as far as the player can reach. */
	private static double farNearness(Camera camera, Entity entity) {
		var from = camera.getPosition();
		var ahead = camera.getLookVector();
		var hit = entity.level()
				.clip(new ClipContext(from, from.add(ahead.x * FARTHEST_LOOK, ahead.y * FARTHEST_LOOK, ahead.z * FARTHEST_LOOK),
						ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, entity));
		return hit.getType() == HitResult.Type.MISS ? 0 : nearness(hit, from);
	}

	private static double nearness(HitResult hit, Vec3 from) {
		return 1 / Math.max(NEAREST, hit.getLocation().distanceTo(from));
	}

	/** @return to the right, in radians */
	public static float roll() {
		return (float) Math.toRadians(HEAD.lean.at);
	}

	/** @return how many blocks lower than usual the head is */
	public static double drop() {
		return HEAD.lower();
	}

	/**
	 * @param ahead how much of the direction of the view goes up, and how much of what is up in the picture
	 * @return how much farther up it has to look because of that, in radians
	 */
	public static float raise(float ahead, float up) {
		return (float) raise(HEAD.lower(), HEAD.nearnessNow(), ahead, up);
	}

	static double raise(double drop, double nearness, double ahead, double up) {
		return Math.atan2(drop * nearness * up, 1 + drop * nearness * ahead);
	}

	private void stop() {
		ahead = 0;
		lean.stop();
		landing.stop();
		breath.stop();
		stillFor = 0;
		nearness = 0;
		edge = 0;
	}

	/**
	 * @param turned degrees to the right since the last picture
	 * @param toTheRight blocks per tick
	 */
	void lean(double turned, double toTheRight, double strength, double pace, double seconds) {
		if (seconds <= 0) {
			return;
		}
		double perSecond = turned / seconds;
		int steps = (int) Math.ceil(seconds / STEP_SECONDS);
		double step = seconds / steps;
		double fade = Math.exp(-step / TURN_SECONDS);
		for (int i = 0; i < steps; i++) {
			ahead = ahead * fade + perSecond * TURN_SECONDS * (1 - fade);
			double wanted = strength
					* (MOST_OF_TURNING * Math.tanh(ahead / USUAL_TURN) + MOST_OF_WALKING * Math.tanh(toTheRight / USUAL_WALK));
			lean.step(wanted, pace, step);
		}
		if (strength == 0 || turned == 0 && toTheRight == 0 && lean.rests()) {
			ahead = 0;
			lean.stop();
		}
	}

	double leaning() {
		return lean.at;
	}

	/** @param speed in blocks per tick */
	void land(double speed, double strength) {
		if (speed > JUMP && speed < FASTEST) {
			landing.push(DEEPEST_LANDING * strength * (1 - Math.exp((JUMP - speed) / HARD)), LANDING_PACE);
		}
	}

	void settle(double pace, double seconds) {
		landing.step(0, pace, seconds);
		if (landing.rests()) {
			landing.stop();
		}
	}

	/** @param hurry how fast it has to end, or 0 for as usual */
	void breathe(double strength, double hurry, double seconds) {
		stillFor = strength > 0 ? stillFor + seconds : 0;
		boolean isBreathing = stillFor > REST_SECONDS;
		breath.step(isBreathing ? strength : 0, isBreathing ? BREATH_COMES : Math.max(BREATH_GOES, hurry), seconds);
		if (!isBreathing && breath.rests()) {
			breath.stop();
			breathTime = 0;
		} else {
			breathTime = (breathTime + seconds) % BREATH_SECONDS;
		}
	}

	/** Breathing out takes a bit longer than breathing in. */
	double lower() {
		double turn = 2 * Math.PI * breathTime / BREATH_SECONDS;
		double up = breath.at * DEEPEST_BREATH * Math.sin(turn + 0.35 * Math.sin(turn));
		return landing.at - Math.rint(up / BREATH_STEP) * BREATH_STEP;
	}

	double nearnessNow() {
		return nearness + edge;
	}

	private boolean isLower() {
		return landing.at != 0 || breath.at != 0;
	}

	/**
	 * Follows at once as long as it is the same thing. The view glides over edges, where something far away begins beside something near.
	 */
	void look(double now, double seconds) {
		if (Math.abs(now - nearness) > EDGE) {
			edge += nearness - now;
		}
		nearness = now;
		edge *= Math.exp(-seconds / EDGE_SECONDS);
	}
}
