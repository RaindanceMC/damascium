package de.raindancer118.damascium.helpers;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A piece of cloth that hangs from the shoulders. It is a net of points that remember where they were a step ago (Verlet), which gravity
 * and air pull at, and whose distances are then put right again a few times. All places are in blocks along the axes of the world, seen
 * from the wearer, so that the net itself never has to cover the way that somebody flies. What it feels of that is the change of the speed.
 */
final class Cloth {
	static final int COLUMNS = 9;
	static final int ROWS = 13;
	static final int POINTS = COLUMNS * ROWS;
	private static final float PIXEL = 1 / 16F;
	static final float WIDTH = 10 * PIXEL;
	static final float LENGTH = 16 * PIXEL;
	/** The shoulders are narrower than the cloth, which is what makes folds. */
	private static final float SEAM = 8.4F * PIXEL;
	private static final float FOLDS = 0.45F * PIXEL;

	/** In ticks. What is drawn lies between the last two steps. */
	static final float STEP = 0.5F;
	private static final float SECONDS = STEP / 20;
	private static final int ROUNDS = 4;
	/** After so many ticks without a picture it begins anew. */
	private static final float LONG_AGO = 6;
	private static final int STEPS_TO_SETTLE = 40;
	private static final double JUMP = 8;

	private static final float GRAVITY = 16;
	/** How fast air stops what moves across it, per second. Along the cloth it hardly does. */
	private static final float DRAG = 0.65F;
	private static final float FRICTION = 3.5F;
	/** Of the speed of the air, so much goes to and fro in waves that run down the cloth. */
	private static final float FLUTTER = 0.5F;
	/** In blocks per second, about that of a sprint. Beyond it the cloth is taut and would only whip about like a flag in a storm. */
	private static final float BREEZE = 6;
	private static final float CALMING = 0.6F;
	/** In blocks per second and step. More happens to those who hit a wall, and would throw the cloth over their heads. */
	private static final float MOST_JERK = 0.3F;
	/** Of a new speed, so much is felt with each step. */
	private static final float SUDDENNESS = 0.08F;
	/** In blocks per second. Faster air pulls at the cloth like this at most, because it lies along it by then. */
	private static final float MOST_WIND = 10;
	private static final float STIFFNESS = 0.2F;
	/** Against swinging to one side as a whole, for which the upper edge would have to give way. */
	private static final float SHEAR = 0.8F;
	/** So much of its width and of any third of its length always stays, or else it would roll up and never open again. */
	private static final float LEAST_WIDTH = 0.8F;
	private static final float LEAST_LENGTH = 0.75F;
	/** The lower edge gets so far to one side, as a part of the length, before the shoulders pull it back. */
	private static final float MOST_ASKEW = 0.08F;
	/** How much of the way back a row goes each time. */
	private static final float EVENNESS = 0.08F;
	private static final int HALF = COLUMNS / 2;
	private static final int THIRD = ROWS / 3;

	/** What the cloth cannot go through: a side of a box that looks away from the back of the wearer. */
	static final class Side {
		/** From the part of the body to the wearer. */
		final Matrix4f place = new Matrix4f();
		/** In blocks. The box begins at top and is that wide to both sides. Outside of it the cloth is free. */
		float halfWidth;
		float top;
		float bottom;
		float back;

		Side box(float halfWidth, float top, float bottom, float back) {
			this.halfWidth = halfWidth * PIXEL;
			this.top = top * PIXEL;
			this.bottom = bottom * PIXEL;
			this.back = back * PIXEL;
			return this;
		}
	}

	/** The air around the wearer. */
	record Air(float x, float y, float z, boolean isWater) {
		static final Air STILL = new Air(0, 0, 0, false);
	}

	private final float[] now = new float[3 * POINTS];
	private final float[] before = new float[3 * POINTS];
	private final float[] normals = new float[3 * POINTS];
	private final float[] drawn = new float[3 * POINTS];
	private final Matrix4f lastBack = new Matrix4f();
	private final Matrix4f back = new Matrix4f();
	private final Vector3f point = new Vector3f();
	private double lastX;
	private double lastY;
	private double lastZ;
	private double lastTime = Double.NEGATIVE_INFINITY;
	private double stepped;
	private float speedX;
	private float speedY;
	private float speedZ;

	/**
	 * Lets time go on until this picture.
	 *
	 * @param time in ticks
	 * @param x where the wearer is in the world, also y and z
	 * @param sides the first one is the back, from whose upper edge the cloth hangs and which it never gets in front of
	 */
	void moveOn(double time, double x, double y, double z, Side[] sides, Air air) {
		if (time == lastTime) {
			return;
		}
		double passed = time - lastTime;
		if (!(passed > 0 && passed < LONG_AGO) || Math.abs(x - lastX) + Math.abs(y - lastY) + Math.abs(z - lastZ) > JUMP) {
			begin(time, sides, air);
		} else {
			float moveX = (float) ((x - lastX) / passed * 20);
			float moveY = (float) ((y - lastY) / passed * 20);
			float moveZ = (float) ((z - lastZ) / passed * 20);
			while (stepped + STEP <= time) {
				stepped += STEP;
				back.set(lastBack).lerp(sides[0].place, (float) Math.clamp((stepped - lastTime) / passed, 0, 1));
				step(moveX, moveY, moveZ, sides, air);
			}
		}
		lastBack.set(sides[0].place);
		lastX = x;
		lastY = y;
		lastZ = z;
		lastTime = time;
		draw((float) ((time - stepped) / STEP), sides[0]);
	}

	private void begin(double time, Side[] sides, Air air) {
		back.set(sides[0].place);
		for (int row = 0; row < ROWS; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				seam(back, column, sides[0], LENGTH * row / (ROWS - 1));
				put(now, 3 * (row * COLUMNS + column), point);
			}
		}
		System.arraycopy(now, 0, before, 0, now.length);
		speedX = speedY = speedZ = 0;
		stepped = time - STEPS_TO_SETTLE * STEP;
		for (int i = 0; i < STEPS_TO_SETTLE; i++) {
			stepped += STEP;
			step(0, 0, 0, sides, air);
		}
	}

	/** Where a column is sewn on, or hangs below that if nothing moves it. */
	private void seam(Matrix4f from, int column, Side side, float below) {
		float across = (float) column / (COLUMNS - 1);
		from.transformPosition((across - 0.5F) * SEAM, side.top + below, side.back + FOLDS + fold(column), point);
	}

	private static float fold(int column) {
		return FOLDS * (float) Math.sin(4 * Math.PI * column / (COLUMNS - 1) + 0.6);
	}

	private static void put(float[] to, int at, Vector3f point) {
		to[at] = point.x;
		to[at + 1] = point.y;
		to[at + 2] = point.z;
	}

	private void step(float moveX, float moveY, float moveZ, Side[] sides, Air air) {
		// Whoever starts to run leaves the cloth behind
		float jerkX = Math.clamp((moveX - speedX) * SUDDENNESS, -MOST_JERK, MOST_JERK);
		float jerkY = Math.clamp((moveY - speedY) * SUDDENNESS, -MOST_JERK, MOST_JERK);
		float jerkZ = Math.clamp((moveZ - speedZ) * SUDDENNESS, -MOST_JERK, MOST_JERK);
		speedX += jerkX;
		speedY += jerkY;
		speedZ += jerkZ;

		findNormals(now);
		float airX = air.x - speedX;
		float airY = air.y - speedY;
		float airZ = air.z - speedZ;
		float wind = (float) Math.sqrt(airX * airX + airY * airY + airZ * airZ);
		float felt = Math.min(1, MOST_WIND / Math.max(wind, 1e-3F));
		airX *= felt;
		airY *= felt;
		airZ *= felt;
		wind *= felt;
		float drag = (air.isWater ? 3 * DRAG : DRAG) * SECONDS;
		float kept = 1 - ((air.isWater ? 4 : 1) * FRICTION + CALMING * Math.max(0, wind - BREEZE)) * SECONDS;
		float gust = FLUTTER * Math.min(wind, BREEZE);
		float fall = (air.isWater ? 0.12F : 1) * GRAVITY * SECONDS * SECONDS;
		float phase = (float) (stepped * (0.10 + 0.035 * Math.min(wind, 12)));
		for (int row = 1; row < ROWS; row++) {
			float loose = (float) row / (ROWS - 1);
			for (int column = 0; column < COLUMNS; column++) {
				int at = 3 * (row * COLUMNS + column);
				float x = now[at];
				float y = now[at + 1];
				float z = now[at + 2];
				float wayX = (x - before[at]) * kept;
				float wayY = (y - before[at + 1]) * kept;
				float wayZ = (z - before[at + 2]) * kept;
				float normalX = normals[at];
				float normalY = normals[at + 1];
				float normalZ = normals[at + 2];
				float wave = gust * loose * (float) Math.sin(2 * Math.PI * (phase - 0.9 * loose) + 0.15 * column);
				float across = (airX - wayX / SECONDS) * normalX + (airY - wayY / SECONDS) * normalY + (airZ - wayZ / SECONDS) * normalZ;
				float push = (across + wave) * drag * SECONDS;
				before[at] = x;
				before[at + 1] = y;
				before[at + 2] = z;
				now[at] = x + wayX + push * normalX - jerkX * SECONDS;
				now[at + 1] = y + wayY + push * normalY - jerkY * SECONDS - fall;
				now[at + 2] = z + wayZ + push * normalZ - jerkZ * SECONDS;
			}
		}
		for (int column = 0; column < COLUMNS; column++) {
			int at = 3 * column;
			before[at] = now[at];
			before[at + 1] = now[at + 1];
			before[at + 2] = now[at + 2];
			seam(back, column, sides[0], 0);
			put(now, at, point);
		}
		float size = (float) Math.cbrt(Math.abs(back.determinant3x3()));
		for (int round = 0; round < ROUNDS; round++) {
			straighten(size, (round & 1) != 0);
			keepStraight(size);
			for (var side : sides) {
				keepOut(side, side == sides[0]);
			}
		}
	}

	/**
	 * Puts the distances between neighbours right, from the shoulders down, so that a pull gets to the lower edge at once.
	 *
	 * @param toLeft from which side, because what is always done in the same order pulls everything to that side
	 */
	private void straighten(float size, boolean toLeft) {
		float down = size * LENGTH / (ROWS - 1);
		float beside = size * WIDTH / (COLUMNS - 1);
		float slanted = (float) Math.sqrt(down * down + beside * beside);
		int next = toLeft ? -1 : 1;
		for (int row = 1; row < ROWS; row++) {
			// The upper edge is sewn on
			float share = row == 1 ? 0 : 0.5F;
			int first = row * COLUMNS + (toLeft ? COLUMNS - 1 : 0);
			for (int step = 0; step < COLUMNS; step++) {
				int at = first + step * next;
				if (step > 0) {
					hold(at - next - COLUMNS, at, slanted, share, SHEAR);
					hold(at - COLUMNS, at - next, slanted, share, SHEAR);
					hold(at - next, at, beside, 0.5F, 1);
				}
				if (step > 1) {
					hold(at - 2 * next, at, 2 * beside, 0.5F, STIFFNESS);
				}
				if (step == HALF || step == COLUMNS - 1) {
					keepApart(at - HALF * next, at, LEAST_WIDTH * HALF * beside, 0.5F);
				}
				if (step == COLUMNS - 1) {
					keepApart(first, at, LEAST_WIDTH * WIDTH * size, 0.5F);
				}
				if (row > 1) {
					hold(at - 2 * COLUMNS, at, 2 * down, row == 2 ? 0 : 0.5F, STIFFNESS);
				}
				if (row >= THIRD) {
					keepApart(at - THIRD * COLUMNS, at, LEAST_LENGTH * THIRD * down, row == THIRD ? 0 : 0.5F);
				}
			}
		}
		// The length last, because that is what one sees most
		for (int at = COLUMNS; at < POINTS; at++) {
			hold(at - COLUMNS, at, down, at < 2 * COLUMNS ? 0 : 0.2F, 1);
		}
	}

	/** @param share how much of the way the first one goes, the second one goes the rest */
	private void hold(int first, int second, float distance, float share, float strength) {
		int a = 3 * first;
		int b = 3 * second;
		float x = now[b] - now[a];
		float y = now[b + 1] - now[a + 1];
		float z = now[b + 2] - now[a + 2];
		float length = (float) Math.sqrt(x * x + y * y + z * z);
		if (length < 1e-6F) {
			return;
		}
		float way = (length - distance) / length * strength;
		now[a] += x * way * share;
		now[a + 1] += y * way * share;
		now[a + 2] += z * way * share;
		now[b] -= x * way * (1 - share);
		now[b + 1] -= y * way * (1 - share);
		now[b + 2] -= z * way * (1 - share);
	}

	/**
	 * Both shoulders hold it, so it can neither swing to one side like something on a single thread nor turn its corners over. Each row
	 * slowly goes back to lying across the back, wherever the row as a whole is.
	 */
	private void keepStraight(float size) {
		for (int row = 1; row < ROWS; row++) {
			int first = 3 * row * COLUMNS;
			float x = 0;
			float y = 0;
			float z = 0;
			for (int at = first; at < first + 3 * COLUMNS; at += 3) {
				x += now[at];
				y += now[at + 1];
				z += now[at + 2];
			}
			x /= COLUMNS;
			y /= COLUMNS;
			z /= COLUMNS;
			float across = ((x - back.m30()) * back.m00() + (y - back.m31()) * back.m01() + (z - back.m32()) * back.m02()) / (size * size);
			float most = MOST_ASKEW * LENGTH * row / (ROWS - 1);
			float way = Math.clamp(across, -most, most) - across;
			for (int column = 0; column < COLUMNS; column++) {
				int at = first + 3 * column;
				float beside = ((float) column / (COLUMNS - 1) - 0.5F) * WIDTH + way;
				float behind = fold(column);
				now[at] += (x + back.m00() * beside + back.m20() * behind - now[at]) * EVENNESS;
				now[at + 1] += (y + back.m01() * beside + back.m21() * behind - now[at + 1]) * EVENNESS;
				now[at + 2] += (z + back.m02() * beside + back.m22() * behind - now[at + 2]) * EVENNESS;
			}
		}
	}

	/** Like {@link #hold}, but only if they are too close. */
	private void keepApart(int first, int second, float least, float share) {
		if (squaredDistance(first, second) < least * least) {
			hold(first, second, least, share, 1);
		}
	}

	private float squaredDistance(int first, int second) {
		int a = 3 * first;
		int b = 3 * second;
		float x = now[b] - now[a];
		float y = now[b + 1] - now[a + 1];
		float z = now[b + 2] - now[a + 2];
		return x * x + y * y + z * z;
	}

	private void keepOut(Side side, boolean isWall) {
		var place = side.place;
		// The place only turns, moves and scales all axes alike, so its columns say how far something is along each
		float scale = place.m20() * place.m20() + place.m21() * place.m21() + place.m22() * place.m22();
		for (int at = 3 * COLUMNS; at < now.length; at += 3) {
			float x = now[at] - place.m30();
			float y = now[at + 1] - place.m31();
			float z = now[at + 2] - place.m32();
			float behind = (x * place.m20() + y * place.m21() + z * place.m22()) / scale;
			if (behind >= side.back) {
				continue;
			}
			if (!isWall) {
				float across = (x * place.m00() + y * place.m01() + z * place.m02()) / scale;
				float along = (x * place.m10() + y * place.m11() + z * place.m12()) / scale;
				if (Math.abs(across) > side.halfWidth || along < side.top || along > side.bottom) {
					continue;
				}
			}
			float way = side.back - behind;
			now[at] += place.m20() * way;
			now[at + 1] += place.m21() * way;
			now[at + 2] += place.m22() * way;
		}
	}

	/** Away from the wearer. */
	private void findNormals(float[] places) {
		for (int row = 0; row < ROWS; row++) {
			int above = Math.max(row - 1, 0) * COLUMNS;
			int below = Math.min(row + 1, ROWS - 1) * COLUMNS;
			for (int column = 0; column < COLUMNS; column++) {
				int left = 3 * (row * COLUMNS + Math.max(column - 1, 0));
				int right = 3 * (row * COLUMNS + Math.min(column + 1, COLUMNS - 1));
				int up = 3 * (above + column);
				int down = 3 * (below + column);
				float acrossX = places[right] - places[left];
				float acrossY = places[right + 1] - places[left + 1];
				float acrossZ = places[right + 2] - places[left + 2];
				float alongX = places[down] - places[up];
				float alongY = places[down + 1] - places[up + 1];
				float alongZ = places[down + 2] - places[up + 2];
				float x = acrossY * alongZ - acrossZ * alongY;
				float y = acrossZ * alongX - acrossX * alongZ;
				float z = acrossX * alongY - acrossY * alongX;
				float length = Math.max((float) Math.sqrt(x * x + y * y + z * z), 1e-9F);
				int at = 3 * (row * COLUMNS + column);
				normals[at] = x / length;
				normals[at + 1] = y / length;
				normals[at + 2] = z / length;
			}
		}
	}

	private void draw(float between, Side side) {
		for (int i = 0; i < drawn.length; i++) {
			drawn[i] = before[i] + (now[i] - before[i]) * between;
		}
		// The shoulders are already where they are in this picture, and whatever hangs from them follows, the upper rows most
		for (int column = 0; column < COLUMNS; column++) {
			seam(side.place, column, side, 0);
			float x = point.x - drawn[3 * column];
			float y = point.y - drawn[3 * column + 1];
			float z = point.z - drawn[3 * column + 2];
			for (int row = 0; row < ROWS; row++) {
				float share = 1 - (float) row / (ROWS - 1);
				int at = 3 * (row * COLUMNS + column);
				drawn[at] += x * share;
				drawn[at + 1] += y * share;
				drawn[at + 2] += z * share;
			}
		}
		findNormals(drawn);
	}

	/** @return x, y and z of each point in this picture, row after row */
	float[] places() {
		return drawn;
	}

	float[] normals() {
		return normals;
	}
}
