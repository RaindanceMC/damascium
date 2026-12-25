package de.raindancer118.damascium.engine;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** Does what swarm.vsh does, for whoever needs corners in the format of Minecraft's particles. */
final class SwarmCorners {
	/** Of a corner. */
	static final int BYTES = 28;
	private static final float SIZE = SwarmPainter.LARGEST / 65535F;
	private static final float TURN = 1 / 65536F;
	private static final float CIRCLE = (float) (2 * Math.PI);

	// Of the one at hand: its middle, and where right, up and to the front of it are
	private static float x;
	private static float y;
	private static float z;
	private static final float[] RIGHT = new float[3];
	private static final float[] UP = new float[3];
	private static final float[] FRONT = new float[3];

	private SwarmCorners() {}

	/**
	 * @param view turns the world to the camera
	 * @param to gets four corners for each side of each of them
	 */
	static void write(long from, int count, boolean isCube, Matrix4f view, float originX, float originY, float originZ, float partialTick,
			long to) {
		for (int i = 0; i < count; i++, from += SwarmPainter.BYTES) {
			float stepX = f(from + 16) - f(from);
			float stepY = f(from + 20) - f(from + 4);
			float stepZ = f(from + 24) - f(from + 8);
			x = originX + f(from) + stepX * partialTick;
			y = originY + f(from + 4) + stepY * partialTick;
			z = originZ + f(from + 8) + stepZ * partialTick;
			float width = Mth.lerp(partialTick, s(from + 40), s(from + 44)) * SIZE;
			float height = Mth.lerp(partialTick, s(from + 42), s(from + 46)) * SIZE;
			int alpha = (int) (Mth.lerp(partialTick, b(from + 30), b(from + 15)) + 0.5F);
			int mode = isCube ? 1 : b(from + 31);
			if (mode == 1) {
				turn(angle(from + 48, partialTick), angle(from + 50, partialTick), angle(from + 52, partialTick));
			} else if (mode == 2) {
				stretch(stepX, stepY, stepZ);
			} else {
				face(view, mode == 3, angle(from + 52, partialTick));
			}
			if (isCube) {
				for (int side = 0; side < 6; side++, to += 4 * BYTES) {
					side(from, side, width, height, alpha, to);
				}
			} else {
				corners(from, RIGHT, UP, width, height, alpha, mode == 1 ? 0.75F + 0.25F * Math.abs(FRONT[1]) : 1, to);
				to += 4 * BYTES;
			}
		}
	}

	private static void turn(float yaw, float pitch, float roll) {
		float sinYaw = Mth.sin(yaw);
		float cosYaw = Mth.cos(yaw);
		float sinPitch = Mth.sin(pitch);
		float cosPitch = Mth.cos(pitch);
		float sinRoll = Mth.sin(roll);
		float cosRoll = Mth.cos(roll);
		set(RIGHT, cosYaw * cosRoll + sinYaw * sinPitch * sinRoll, cosPitch * sinRoll, -sinYaw * cosRoll + cosYaw * sinPitch * sinRoll);
		set(UP, -cosYaw * sinRoll + sinYaw * sinPitch * cosRoll, cosPitch * cosRoll, sinYaw * sinRoll + cosYaw * sinPitch * cosRoll);
		set(FRONT, sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
	}

	private static void stretch(float stepX, float stepY, float stepZ) {
		set(UP, stepX, stepY, stepZ);
		if (!normalize(UP)) {
			set(UP, 0, 1, 0);
		}
		cross(x, y, z);
		if (!normalize(RIGHT)) {
			set(RIGHT, 1, 0, 0);
		}
	}

	/** Upwards times this, to the right. */
	private static void cross(float x, float y, float z) {
		set(RIGHT, UP[1] * z - UP[2] * y, UP[2] * x - UP[0] * z, UP[0] * y - UP[1] * x);
	}

	private static void face(Matrix4f view, boolean isUpright, float roll) {
		if (isUpright) {
			set(UP, 0, 1, 0);
			set(RIGHT, view.m00(), 0, view.m20());
			if (!normalize(RIGHT)) {
				set(RIGHT, 1, 0, 0);
			}
			return;
		}
		float sin = Mth.sin(roll);
		float cos = Mth.cos(roll);
		set(RIGHT, view.m00() * cos + view.m01() * sin, view.m10() * cos + view.m11() * sin, view.m20() * cos + view.m21() * sin);
		set(UP, view.m01() * cos - view.m00() * sin, view.m11() * cos - view.m10() * sin, view.m21() * cos - view.m20() * sin);
	}

	private static void side(long from, int side, float width, float height, int alpha, long to) {
		var out = side < 2 ? RIGHT : side < 4 ? UP : FRONT;
		var across = side < 2 ? FRONT : RIGHT;
		var up = side < 2 || side >= 4 ? UP : FRONT;
		float far = (side & 1) == 0 ? 1 : -1;
		float bright = 0.6F * out[0] * out[0] + (out[1] * far > 0 ? 1 : 0.5F) * out[1] * out[1] + 0.8F * out[2] * out[2];
		float reach = far * (side >= 2 && side < 4 ? height : width);
		x += out[0] * reach;
		y += out[1] * reach;
		z += out[2] * reach;
		corners(from, across, up, width, side >= 2 && side < 4 ? width : height, alpha, bright, to);
		x -= out[0] * reach;
		y -= out[1] * reach;
		z -= out[2] * reach;
	}

	private static void corners(long from, float[] right, float[] up, float width, float height, int alpha, float bright, long to) {
		int color = MemoryUtil.memGetInt(from + 12);
		int shaded = (int) ((color & 255) * bright) | (int) ((color >> 8 & 255) * bright) << 8 | (int) ((color >> 16 & 255) * bright) << 16
				| alpha << 24;
		int light = b(from + 28) << 4 | b(from + 29) << 20;
		for (int corner = 0; corner < 4; corner++, to += BYTES) {
			float across = corner < 2 ? -width : width;
			float upwards = corner == 0 || corner == 3 ? height : -height;
			MemoryUtil.memPutFloat(to, x + right[0] * across + up[0] * upwards);
			MemoryUtil.memPutFloat(to + 4, y + right[1] * across + up[1] * upwards);
			MemoryUtil.memPutFloat(to + 8, z + right[2] * across + up[2] * upwards);
			MemoryUtil.memPutFloat(to + 12, s(from + (corner < 2 ? 32 : 36)) / 65535F);
			MemoryUtil.memPutFloat(to + 16, s(from + (corner == 0 || corner == 3 ? 34 : 38)) / 65535F);
			MemoryUtil.memPutInt(to + 20, shaded);
			MemoryUtil.memPutInt(to + 24, light);
		}
	}

	/** Goes the short way around. */
	private static float angle(long at, float partialTick) {
		float before = s(at) * TURN;
		float step = s(at + 6) * TURN - before;
		return (before + (step - (float) Math.floor(step + 0.5F)) * partialTick) * CIRCLE;
	}

	private static boolean normalize(float[] vector) {
		float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
		if (length < 1e-5F) {
			return false;
		}
		set(vector, vector[0] / length, vector[1] / length, vector[2] / length);
		return true;
	}

	private static void set(float[] vector, float x, float y, float z) {
		vector[0] = x;
		vector[1] = y;
		vector[2] = z;
	}

	private static float f(long at) {
		return MemoryUtil.memGetFloat(at);
	}

	private static int s(long at) {
		return MemoryUtil.memGetShort(at) & 0xFFFF;
	}

	private static int b(long at) {
		return MemoryUtil.memGetByte(at) & 0xFF;
	}
}
