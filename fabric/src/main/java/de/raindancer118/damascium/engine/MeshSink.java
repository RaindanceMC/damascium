package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** Takes the corners Minecraft's block renderers emit and stores them packed, sorted by layer and side. */
final class MeshSink implements VertexConsumer {
	/** Quads per group beyond this would not fit the 16 bit counters on the graphics card. */
	private static final int MOST = 0xFFFF;

	private final int[][] groups = new int[Mesh.GROUPS][256 * Quads.INTS];
	/** The smallest and the largest corner of each quad, see {@link Quads#low}. */
	private final int[][] extents = new int[Mesh.GROUPS][2 * 256];
	private final int[] counts = new int[Mesh.GROUPS];
	private final int[] quad = new int[Quads.INTS];
	/** One {@link Mark} per quad, null unless a shader pack wants them. */
	private int[][] marks;
	private int mark;
	private Style style = Style.MINECRAFT;
	/** What darkens the next quad besides the occlusion of its corners. Only used if that goes into the alpha. */
	float brightness = 1;
	private int[] packedMarks = {};
	/** Whether to store both sides of a plane as one quad, see {@link Pairs}. */
	static boolean pairing = true;
	/** See {@link Mesh#leaks}. */
	private int leaks;
	private boolean closed;
	private int[] packed = {};
	private int[] boxes = {};
	private int layer;
	private int corners;
	private float x;
	private float y;
	private float z;
	private int color = -1;
	private float u;
	private float v;
	private int light;

	void start(Style style) {
		this.style = style;
		marks = !style.marks() ? null : marks == null ? new int[Mesh.GROUPS][256] : marks;
	}

	/** @param closed whether what comes next is a full block that nothing can be seen through */
	void closed(boolean closed) {
		this.closed = closed;
	}

	/** A full block has a hole. */
	void leak() {
		leaks = (1 << Quads.SIDES) - 1;
	}

	void mark(int mark) {
		this.mark = mark;
	}

	void begin(int layer) {
		finishCorner();
		corners = 0;
		this.layer = layer;
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		finishCorner();
		this.x = x;
		this.y = y;
		this.z = z;
		corners++;
		return this;
	}

	/** A corner is complete once the next one starts, because the calls in between may come in any order. */
	private void finishCorner() {
		if (corners == 0) {
			return;
		}
		Quads.corner(quad, (corners - 1) * Quads.CORNER_INTS, x, y, z, color, u, v, light);
		if (corners == 4) {
			store(null);
			corners = 0;
		}
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		color = red & 0xFF | (green & 0xFF) << 8 | (blue & 0xFF) << 16 | alpha << 24;
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		this.u = u;
		this.v = v;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int block, int sky) {
		light = block & 0xFFFF | sky << 16;
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}

	/** Same arithmetic as the default method, without the detour over byte buffers and single corners. */
	@Override
	public void putBulkData(PoseStack.Pose pose, BakedQuad baked, float[] brightness, float red, float green, float blue, float alpha, int[] lights,
		int overlay, boolean tinted) {
		finishCorner();
		corners = 0;
		int[] data = baked.getVertices();
		Matrix4f matrix = pose.pose();
		int cornerAlpha;
		for (int i = 0; i < 4; i++) {
			int at = i * 8;
			float px = Float.intBitsToFloat(data[at]);
			float py = Float.intBitsToFloat(data[at + 1]);
			float pz = Float.intBitsToFloat(data[at + 2]);
			float dark = brightness[i];
			if (style.occlusionInAlpha()) {
				dark = 1;
			}
			float r = dark * red;
			float g = dark * green;
			float b = dark * blue;
			cornerAlpha = (int) (alpha * 255.0F);
			if (tinted) {
				int stored = data[at + 3];
				r = (stored & 255) * dark * red;
				g = (stored >> 8 & 255) * dark * green;
				b = (stored >> 16 & 255) * dark * blue;
				cornerAlpha = Additions.alpha(alpha, stored);
			} else {
				r *= 255.0F;
				g *= 255.0F;
				b *= 255.0F;
			}
			Quads.corner(quad, i * Quads.CORNER_INTS,
				matrix.m00() * px + matrix.m10() * py + matrix.m20() * pz + matrix.m30(),
				matrix.m01() * px + matrix.m11() * py + matrix.m21() * pz + matrix.m31(),
				matrix.m02() * px + matrix.m12() * py + matrix.m22() * pz + matrix.m32(),
				(int) r & 255 | ((int) g & 255) << 8 | ((int) b & 255) << 16 | (style.occlusionInAlpha() ? (int) (brightness[i] * 255.0F) : cornerAlpha) << 24,
				Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]), Additions.light(lights[i], data[at + 6]));
		}
		store(Baked.of(baked));
	}

	/** @param tint 0xRRGGBB, @param shade and light one value per corner */
	void quad(BakedQuad baked, float x, float y, float z, float[] shade, int tint, int[] light) {
		int[] data = baked.getVertices();
		for (int i = 0; i < 4; i++) {
			int at = i * 8;
			Quads.corner(quad, i * Quads.CORNER_INTS, x + Float.intBitsToFloat(data[at]), y + Float.intBitsToFloat(data[at + 1]), z + Float.intBitsToFloat(data[at + 2]),
				color(data[at + 3], shade[i], tint) & 0xFFFFFF | Additions.alpha(1, data[at + 3]) << 24, Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]), Additions.light(light[i], data[at + 6]));
		}
		store(Baked.of(baked));
	}

	/** The same for a block without offset, which only has to be moved. */
	void quad(Baked baked, int x, int y, int z, float[] shade, int tint, int[] light) {
		int layer = this.layer == Layer.MIPPED && baked.opaque ? Layer.SOLID : this.layer;
		int group = group(layer, baked.side);
		note(group, baked);
		int at = add(group, baked.low + (x << 5 | y << 15 | z << 25), baked.high + (x << 5 | y << 15 | z << 25));
		if (at < 0) {
			return;
		}
		int[] to = groups[group];
		int[] from = baked.corners;
		int moveXY = x << 11 | y << 27;
		int moveZ = z << 11;
		for (int i = 0; i < 4; i++) {
			int corner = i * Quads.CORNER_INTS;
			to[at + corner] = from[corner] + moveXY;
			to[at + corner + 1] = from[corner + 1] + moveZ | (light[i] & 0xFF) << 16 | (light[i] >> 16 & 0xFF) << 24;
			to[at + corner + 2] = color(from[corner + 2], shade[i], tint);
			to[at + corner + 3] = from[corner + 3];
		}
		pair(group);
	}

	private int color(int stored, float shade, int tint) {
		int alpha = 255;
		if (style.occlusionInAlpha()) {
			alpha = (int) (shade * 255);
			shade = brightness;
		}
		int r = (int) ((stored & 255) * shade * ((tint >> 16 & 255) / 255.0F));
		int g = (int) ((stored >> 8 & 255) * shade * ((tint >> 8 & 255) / 255.0F));
		int b = (int) ((stored >> 16 & 255) * shade * ((tint & 255) / 255.0F));
		return r & 255 | (g & 255) << 8 | (b & 255) << 16 | alpha << 24;
	}

	private int layerOf(Baked baked) {
		return layer == Layer.MIPPED && baked.opaque ? Layer.SOLID : layer;
	}

	private static int group(int layer, int side) {
		return layer < Layer.OPAQUE ? layer * Quads.SIDES + side : layer == Layer.TRANSLUCENT ? Mesh.TRANSLUCENT : Mesh.TRIPWIRE;
	}

	/** Makes room for one more. @return where, or -1 if there are too many */
	private int add(int group, int low, int high) {
		int count = counts[group];
		if (count == MOST) {
			return -1;
		}
		if (groups[group].length < (count + 1) * Quads.INTS) {
			groups[group] = Arrays.copyOf(groups[group], groups[group].length * 2);
			extents[group] = Arrays.copyOf(extents[group], extents[group].length * 2);
		}
		if (marks != null) {
			if (marks[group].length == count) {
				marks[group] = Arrays.copyOf(marks[group], count * 2);
			}
			marks[group][count] = mark;
		}
		extents[group][2 * count] = low;
		extents[group][2 * count + 1] = high;
		counts[group]++;
		return count * Quads.INTS;
	}

	private void note(int group, Baked baked) {
		if (group < Quads.SIDES && !(closed && baked != null && baked.whole)) {
			leaks |= 1 << group;
		}
	}

	private void store(Baked baked) {
		int layer = baked == null ? this.layer : layerOf(baked);
		int group = group(layer, layer < Layer.OPAQUE ? Quads.side(quad, 0) : 0);
		note(group, baked);
		int at = add(group, Quads.low(quad, 0), Quads.high(quad, 0));
		if (at >= 0) {
			System.arraycopy(quad, 0, groups[group], at, Quads.INTS);
			pair(group);
		}
	}

	private void pair(int group) {
		int kind = Pairs.kind(group);
		if (kind == Pairs.NONE || marks != null) {
			return;
		}
		int last = (counts[group] - 1) * Quads.INTS;
		Pairs.disguise(groups[group], last);
		if (last > 0 && pairing && Pairs.join(groups[group], last, kind)) {
			counts[group]--;
		}
	}

	/** Hands the collected quads over and starts from scratch. */
	void finish(Mesh mesh, float cameraX, float cameraY, float cameraZ) {
		begin(0);
		int total = 0;
		for (int count : counts) {
			total += count;
		}
		System.arraycopy(counts, 0, mesh.counts, 0, counts.length);
		mesh.leaks = leaks;
		leaks = 0;
		if (total == 0) {
			return;
		}
		int translucent = mesh.counts[Mesh.TRANSLUCENT];
		if (translucent > 1 && Blending.dependsOnCamera(groups[Mesh.TRANSLUCENT], translucent)) {
			mesh.sortable = Arrays.copyOf(groups[Mesh.TRANSLUCENT], translucent * Quads.INTS);
			var order = Blending.sort(mesh.sortable, groups[Mesh.TRANSLUCENT], translucent, cameraX, cameraY, cameraZ);
			if (marks != null) {
				mesh.sortableMarks = Arrays.copyOf(marks[Mesh.TRANSLUCENT], translucent);
				System.arraycopy(Blending.sort(mesh.sortableMarks, order), 0, marks[Mesh.TRANSLUCENT], 0, translucent);
			}
		}
		// Every gap is shorter than what follows it
		reserve(2 * total);
		int length = 0;
		var bounds = new Bounds();
		for (int group = 0; group < Mesh.GROUPS; group++) {
			int count = mesh.counts[group];
			if (group >= Mesh.TRANSLUCENT) {
				System.arraycopy(groups[group], 0, packed, length * Quads.INTS, count * Quads.INTS);
				if (marks != null) {
					System.arraycopy(marks[group], 0, packedMarks, length, count);
				}
				length += count;
				continue;
			}
			int start = length;
			int side = group % Quads.SIDES;
			int[] order = Quads.outerFirst(groups[group], count, side);
			for (int i = 0; i < count; ) {
				int size = Quads.together(groups[group], count, order, i, side);
				int gap = Quads.gap(length, size);
				if (length - start + gap + count - i > MOST) {
					gap = 0;
				}
				for (; gap > 0; gap--) {
					Arrays.fill(packed, length * Quads.INTS, (length + 1) * Quads.INTS, 0);
					boxes[2 * length] = 1;
					boxes[2 * length + 1] = 0;
					length++;
				}
				for (int end = i + size; i < end; i++) {
					int from = order == null ? i : order[i];
					System.arraycopy(groups[group], from * Quads.INTS, packed, length * Quads.INTS, Quads.INTS);
					if (marks != null) {
						packedMarks[length] = marks[group][from];
					}
					boxes[2 * length] = extents[group][2 * from];
					boxes[2 * length + 1] = extents[group][2 * from + 1];
					length++;
				}
			}
			mesh.counts[group] = length - start;
		}
		for (int group = 0; group < Mesh.GROUPS; group++) {
			for (int i = 0; i < counts[group]; i++) {
				bounds.add(extents[group][2 * i], extents[group][2 * i + 1]);
			}
		}
		Arrays.fill(counts, 0);
		mesh.total = length;
		mesh.quads = copy(packed, length * Quads.INTS);
		mesh.boxes = copy(boxes, 2 * mesh.opaque());
		mesh.marks = marks == null ? null : copy(packedMarks, length);
		mesh.low = bounds.low();
		mesh.high = bounds.high();
	}

	private void reserve(int quads) {
		if (boxes.length < 2 * quads) {
			packed = new int[quads * Quads.INTS];
			boxes = new int[2 * quads];
		}
		if (marks != null && packedMarks.length < quads) {
			packedMarks = new int[quads];
		}
	}

	private static ByteBuffer copy(int[] data, int length) {
		var copy = MemoryUtil.memAlloc(4 * length);
		copy.asIntBuffer().put(data, 0, length);
		return copy;
	}

	/** Smallest box around all quads, rounded outwards from 1/32 to quarters of a block. */
	private static final class Bounds {
		private int x0 = 1023;
		private int y0 = 1023;
		private int z0 = 1023;
		private int x1;
		private int y1;
		private int z1;

		void add(int low, int high) {
			x0 = Math.min(x0, low & 1023);
			y0 = Math.min(y0, low >> 10 & 1023);
			z0 = Math.min(z0, low >> 20 & 1023);
			x1 = Math.max(x1, high & 1023);
			y1 = Math.max(y1, high >> 10 & 1023);
			z1 = Math.max(z1, high >> 20 & 1023);
		}

		int low() {
			return x0 >> 3 | y0 >> 3 << 8 | z0 >> 3 << 16;
		}

		int high() {
			return x1 + 7 >> 3 | y1 + 7 >> 3 << 8 | z1 + 7 >> 3 << 16;
		}
	}
}
