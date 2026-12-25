package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;

/** Moves the player's eyes the same way for everybody: along a flight, or from side to side at one place. */
final class Motion {
	private static final double TURNS_PER_SECOND = 1.3;
	private static final double DEGREES_IN_FLIGHT = 50;
	private static final double DEGREES_AT_PLACE = 45;

	/** Null while the player stands. */
	private static Spot flight;
	private static double height;
	private static boolean isTurning;
	/** The direction that the turning goes around. */
	private static float middle;
	private static long started;
	private static double spinning;

	private Motion() {}

	static void takeOff(Spot spot) {
		height = Minecraft.getInstance().player.getY();
		started = System.nanoTime();
		flight = spot;
	}

	static void land() {
		flight = null;
	}

	/** So that the next round flies over the same chunks. */
	static void returnToStart(Spot spot) {
		land();
		Minecraft.getInstance().player.setPos(spot.x(), height, spot.z());
	}

	static void turn(float yaw) {
		middle = yaw;
		started = System.nanoTime();
		isTurning = true;
	}

	static boolean isTurning() {
		return isTurning;
	}

	static void stopTurning() {
		isTurning = false;
	}

	/** Looks straight ahead again. */
	static void stopTurning(Spot spot) {
		if (isTurning) {
			isTurning = false;
			look(spot.yaw());
		}
	}

	static void look(float yaw) {
		var player = Minecraft.getInstance().player;
		player.setYRot(yaw);
		player.yRotO = player.getYRot();
	}

	/** @param speed degrees per second from now on, for as long as {@link #spin()} is called */
	static void spin(double speed) {
		spinning = speed;
		started = System.nanoTime();
	}

	static void spin() {
		if (spinning != 0) {
			long now = System.nanoTime();
			look(Minecraft.getInstance().player.getYRot() + (float) (spinning * (now - started) / 1e9));
			started = now;
		}
	}

	/** @param now when the frame ended */
	static void afterFrame(long now) {
		double seconds = (now - started) / 1e9;
		if (flight != null) {
			fly(seconds);
		} else if (isTurning) {
			look((float) (middle + DEGREES_AT_PLACE * Math.sin(seconds * TURNS_PER_SECOND)));
		} else if (Duel.PROOF && Measurement.isRunning()) {
			jumpAround(Measurement.frames());
		}
	}

	/** Looks around meanwhile, like a player does. */
	private static void fly(double seconds) {
		double angle = Math.toRadians(flight.yaw());
		double x = flight.x() - Math.sin(angle) * flight.speed() * seconds;
		double z = flight.z() + Math.cos(angle) * flight.speed() * seconds;
		var player = Minecraft.getInstance().player;
		player.setPos(x, height, z);
		player.setOldPosAndRot();
		player.setXRot(flight.pitch());
		look(flight.yaw() + (float) (DEGREES_IN_FLIGHT * Math.sin(seconds * TURNS_PER_SECOND)));
	}

	/** Jumps and turns uncover the most. Between them it stands still for a few frames, that takes a shortcut of its own. */
	private static void jumpAround(int frames) {
		int degrees = frames % 40 == 0 ? 137 : frames % 20 < 6 ? 0 : 3;
		look(Minecraft.getInstance().player.getYRot() + degrees);
	}
}
