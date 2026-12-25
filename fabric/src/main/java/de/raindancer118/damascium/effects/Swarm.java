package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.engine.SwarmPainter;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/**
 * Many small things that are drawn at once. Everything about them lies in arrays, so a leaf costs no object. They only change in a tick,
 * and the graphics card moves them in between.
 */
final class Swarm {
	/** How a picture stands in the world. */
	static final byte FACING = 0;
	/** Turned by the three angles. Cubes always are. */
	static final byte TURNED = 1;
	/** Stretched along the way it goes. */
	static final byte STREAK = 2;
	/** Turns to the camera, but stays upright. */
	static final byte UPRIGHT = 3;

	private static final int FIRST_ROOM = 64;

	/** The most there can ever be. */
	final int capacity;
	int count;

	Mote[] kind;
	int[] age;
	int[] life;
	double[] x;
	double[] y;
	double[] z;
	double[] oldX;
	double[] oldY;
	double[] oldZ;
	float[] speedX;
	float[] speedY;
	float[] speedZ;
	/** Half of the size, in blocks. */
	float[] width;
	float[] height;
	float[] oldWidth;
	float[] oldHeight;
	/** In turns, so 1 is once around. */
	float[] yaw;
	float[] pitch;
	float[] roll;
	float[] oldYaw;
	float[] oldPitch;
	float[] oldRoll;
	/** Red in the lowest byte, without transparency. */
	int[] color;
	float[] alpha;
	float[] oldAlpha;
	/** From 0 to 15 each: of blocks, and of the sky in the higher byte. */
	int[] light;
	/** Whether it is as bright in the dark. */
	boolean[] glows;
	long[] sprite;
	byte[] mode;
	/** Whatever its kind wants to remember. */
	float[] a;
	float[] b;
	int[] state;
	/** The block it was in when somebody looked last, and what was there. */
	long[] cell;
	byte[] medium;

	private long memory;
	private int memoryRoom;
	/** How many of them the graphics card may know. Whatever has come since the last tick waits for the next one. */
	int written;
	private boolean isNew;
	/** The block that the written places are counted from. */
	private int originX;
	private int originY;
	private int originZ;

	Swarm(int capacity) {
		this.capacity = capacity;
		grow(FIRST_ROOM);
	}

	private void grow(int room) {
		kind = kind == null ? new Mote[room] : Arrays.copyOf(kind, room);
		age = resized(age, room);
		life = resized(life, room);
		x = resized(x, room);
		y = resized(y, room);
		z = resized(z, room);
		oldX = resized(oldX, room);
		oldY = resized(oldY, room);
		oldZ = resized(oldZ, room);
		speedX = resized(speedX, room);
		speedY = resized(speedY, room);
		speedZ = resized(speedZ, room);
		width = resized(width, room);
		height = resized(height, room);
		oldWidth = resized(oldWidth, room);
		oldHeight = resized(oldHeight, room);
		yaw = resized(yaw, room);
		pitch = resized(pitch, room);
		roll = resized(roll, room);
		oldYaw = resized(oldYaw, room);
		oldPitch = resized(oldPitch, room);
		oldRoll = resized(oldRoll, room);
		color = resized(color, room);
		alpha = resized(alpha, room);
		oldAlpha = resized(oldAlpha, room);
		light = resized(light, room);
		glows = glows == null ? new boolean[room] : Arrays.copyOf(glows, room);
		sprite = sprite == null ? new long[room] : Arrays.copyOf(sprite, room);
		mode = mode == null ? new byte[room] : Arrays.copyOf(mode, room);
		a = resized(a, room);
		b = resized(b, room);
		state = resized(state, room);
		cell = cell == null ? new long[room] : Arrays.copyOf(cell, room);
		medium = medium == null ? new byte[room] : Arrays.copyOf(medium, room);
	}

	private static int[] resized(int[] old, int room) {
		return old == null ? new int[room] : Arrays.copyOf(old, room);
	}

	private static float[] resized(float[] old, int room) {
		return old == null ? new float[room] : Arrays.copyOf(old, room);
	}

	private static double[] resized(double[] old, int room) {
		return old == null ? new double[room] : Arrays.copyOf(old, room);
	}

	boolean isFull() {
		return count == capacity;
	}

	/** @return the number of a new one that stands still and cannot be seen yet, or -1 if there are too many */
	int add(Mote kind, int life, double x, double y, double z) {
		if (count == capacity) {
			return -1;
		}
		if (count == age.length) {
			grow(Math.min(capacity, 2 * count));
		}
		int i = count++;
		this.kind[i] = kind;
		this.life[i] = life;
		age[i] = 0;
		this.x[i] = oldX[i] = x;
		this.y[i] = oldY[i] = y;
		this.z[i] = oldZ[i] = z;
		speedX[i] = speedY[i] = speedZ[i] = 0;
		width[i] = height[i] = oldWidth[i] = oldHeight[i] = 0;
		yaw[i] = pitch[i] = roll[i] = oldYaw[i] = oldPitch[i] = oldRoll[i] = 0;
		color[i] = 0xFFFFFF;
		alpha[i] = oldAlpha[i] = 0;
		light[i] = 0;
		glows[i] = false;
		sprite[i] = Sprite.PLAIN;
		mode[i] = FACING;
		a[i] = b[i] = 0;
		state[i] = 0;
		cell[i] = Long.MIN_VALUE;
		medium[i] = Ground.FREE;
		return i;
	}

	void size(int i, float width, float height) {
		this.width[i] = oldWidth[i] = width;
		this.height[i] = oldHeight[i] = height;
	}

	void speed(int i, float x, float y, float z) {
		speedX[i] = x;
		speedY[i] = y;
		speedZ[i] = z;
	}

	void turn(int i, float yaw, float pitch, float roll) {
		this.yaw[i] = oldYaw[i] = yaw;
		this.pitch[i] = oldPitch[i] = pitch;
		this.roll[i] = oldRoll[i] = roll;
	}

	/** Goes on with its speed, whatever is in the way. */
	void move(int i) {
		x[i] += speedX[i];
		y[i] += speedY[i];
		z[i] += speedZ[i];
	}

	/** @return how much of it is over, from 0 to 1 */
	float progress(int i) {
		return (float) age[i] / life[i];
	}

	/** Comes and goes softly. */
	void fade(int i, float strongest, int in, int out) {
		alpha[i] = strongest * Math.min(1, Math.min((float) age[i] / in, (float) (life[i] - age[i]) / out));
	}

	void tick() {
		if (count == 0) {
			return;
		}
		System.arraycopy(x, 0, oldX, 0, count);
		System.arraycopy(y, 0, oldY, 0, count);
		System.arraycopy(z, 0, oldZ, 0, count);
		System.arraycopy(width, 0, oldWidth, 0, count);
		System.arraycopy(height, 0, oldHeight, 0, count);
		System.arraycopy(yaw, 0, oldYaw, 0, count);
		System.arraycopy(pitch, 0, oldPitch, 0, count);
		System.arraycopy(roll, 0, oldRoll, 0, count);
		System.arraycopy(alpha, 0, oldAlpha, 0, count);
		for (int i = count - 1; i >= 0; i--) {
			// Kinds that end in between fade out first, so nobody sees the end
			if (++age[i] > life[i] || !kind[i].tick(this, i)) {
				remove(i);
			}
		}
	}

	/** The last one takes its place. */
	void remove(int i) {
		int last = --count;
		if (i != last) {
			kind[i] = kind[last];
			age[i] = age[last];
			life[i] = life[last];
			x[i] = x[last];
			y[i] = y[last];
			z[i] = z[last];
			oldX[i] = oldX[last];
			oldY[i] = oldY[last];
			oldZ[i] = oldZ[last];
			speedX[i] = speedX[last];
			speedY[i] = speedY[last];
			speedZ[i] = speedZ[last];
			width[i] = width[last];
			height[i] = height[last];
			oldWidth[i] = oldWidth[last];
			oldHeight[i] = oldHeight[last];
			yaw[i] = yaw[last];
			pitch[i] = pitch[last];
			roll[i] = roll[last];
			oldYaw[i] = oldYaw[last];
			oldPitch[i] = oldPitch[last];
			oldRoll[i] = oldRoll[last];
			color[i] = color[last];
			alpha[i] = alpha[last];
			oldAlpha[i] = oldAlpha[last];
			light[i] = light[last];
			glows[i] = glows[last];
			sprite[i] = sprite[last];
			mode[i] = mode[last];
			a[i] = a[last];
			b[i] = b[last];
			state[i] = state[last];
			cell[i] = cell[last];
			medium[i] = medium[last];
		}
		kind[last] = null;
	}

	void clear() {
		Arrays.fill(kind, 0, count, null);
		count = 0;
		written = 0;
	}

	/** Puts down what the graphics card has to know until the next tick. */
	void write(int originX, int originY, int originZ) {
		this.originX = originX;
		this.originY = originY;
		this.originZ = originZ;
		if (memoryRoom < count) {
			memoryRoom = Math.min(capacity, Math.max(2 * memoryRoom, count));
			memory = MemoryUtil.nmemReallocChecked(memory, (long) memoryRoom * SwarmPainter.BYTES);
		}
		for (int i = 0; i < count; i++) {
			long to = memory + (long) i * SwarmPainter.BYTES;
			MemoryUtil.memPutFloat(to, (float) (oldX[i] - originX));
			MemoryUtil.memPutFloat(to + 4, (float) (oldY[i] - originY));
			MemoryUtil.memPutFloat(to + 8, (float) (oldZ[i] - originZ));
			MemoryUtil.memPutInt(to + 12, color[i] | part(alpha[i]) << 24);
			MemoryUtil.memPutFloat(to + 16, (float) (x[i] - originX));
			MemoryUtil.memPutFloat(to + 20, (float) (y[i] - originY));
			MemoryUtil.memPutFloat(to + 24, (float) (z[i] - originZ));
			MemoryUtil.memPutInt(to + 28, (glows[i] ? 0x0F0F : light[i]) | part(oldAlpha[i]) << 16 | mode[i] << 24);
			MemoryUtil.memPutLong(to + 32, sprite[i]);
			MemoryUtil.memPutLong(to + 40, size(oldWidth[i]) | size(oldHeight[i]) << 16 | size(width[i]) << 32 | size(height[i]) << 48);
			MemoryUtil.memPutLong(to + 48, turn(oldYaw[i]) | turn(oldPitch[i]) << 16 | turn(oldRoll[i]) << 32 | turn(yaw[i]) << 48);
			MemoryUtil.memPutLong(to + 56, turn(pitch[i]) | turn(roll[i]) << 16);
		}
		written = count;
		isNew = true;
	}

	private static int part(float share) {
		return share <= 0 ? 0 : share >= 1 ? 255 : (int) (share * 255 + 0.5F);
	}

	private static long size(float blocks) {
		return Math.clamp((int) (blocks * (65536 / SwarmPainter.LARGEST)), 0, 65535);
	}

	/** Whole turns do not matter. */
	private static long turn(float turns) {
		return (int) (turns * 65536) & 0xFFFF;
	}

	/** @param partialTick how much of the time until the next tick is over */
	void draw(SwarmPainter painter, double cameraX, double cameraY, double cameraZ, float partialTick) {
		painter.draw(memory, written, isNew, (float) (originX - cameraX), (float) (originY - cameraY), (float) (originZ - cameraZ),
				partialTick);
		isNew = false;
	}
}
