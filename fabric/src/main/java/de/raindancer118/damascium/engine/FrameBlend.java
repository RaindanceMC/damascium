package de.raindancer118.damascium.engine;

import org.lwjgl.system.MemoryUtil;

/** Pictures between two pictures of a moving texture, with the same products and sums as SpriteContents.InterpolationData. */
final class FrameBlend {
	private final double[] ofNow = new double[256];
	private final double[] ofNext = new double[256];

	void share(int passed, int time) {
		double share = 1.0 - (double) passed / time;
		for (int value = 0; value < 256; value++) {
			ofNow[value] = share * value;
			ofNext[value] = (1.0 - share) * value;
		}
	}

	private int mix(int now, int next) {
		return (int) (ofNow[now & 0xFF] + ofNext[next & 0xFF]);
	}

	void row(long now, long next, long to, int count) {
		for (long end = now + 4L * count; now < end; now += 4, next += 4, to += 4) {
			int a = MemoryUtil.memGetInt(now);
			int b = MemoryUtil.memGetInt(next);
			MemoryUtil.memPutInt(to, a & 0xFF000000 | mix(a >> 16, b >> 16) << 16 | mix(a >> 8, b >> 8) << 8 | mix(a, b));
		}
	}
}
