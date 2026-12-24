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
	private static final int[] NOTHING = {};
	private final int[][] groups = new int[Mesh.GROUPS][256 * Quads.INTS];
	/** The smallest and the largest corner of each quad, see {@link Quads#low}. */
	private final int[][] extents = new int[Mesh.GROUPS][2 * 256];
	private final int[] counts = new int[Mesh.GROUPS];
	private final int[] quad = new int[Quads.INTS];
	/** One {@link Mark} per quad, null unless a shader pack wants them. */
	private int[][] marks;
	private int mark;
	private MeshStyle style = MeshStyle.MINECRAFT;
	private float red = 1;
	private float green = 1;
	private float blue = 1;
	/** What darkens the next quad besides the occlusion of its corners. Only used if that goes into the alpha. */
	float brightness = 1;
	/** Whether to store both sides of a plane as one quad, see {@link QuadPairs}. */
	static boolean pairing = true;
	/** See {@link Mesh#leaks}. */
	private int leaks;
	private boolean closed;
	/** See {@link Mesh#sheer}. */
	private boolean sheer;
	private final QuadPacker packer = new QuadPacker();
	private int layer;
	private int corners;
	private float x;
	private float y;
	private float z;
	private int color = -1;
	/** Quads made of single corners, see {@link #record}. Null if nobody wants to know. */
	private int[] recorded;
	private float u;
	private float v;
	private int light;

	void start(MeshStyle style) {
		this.style = style;
		recorded = null;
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
			if (recorded != null) {
				int length = recorded.length;
				recorded = Arrays.copyOf(recorded, length + Quads.INTS);
				System.arraycopy(quad, 0, recorded, length, Quads.INTS);
			}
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

	/** From now on keeps the quads that are made of single corners. */
	void record(boolean on) {
		recorded = on ? NOTHING : null;
	}

	/** @return the quads since {@link #record}, moved from this block to the first one */
	int[] recorded(int x, int y, int z) {
		begin(layer);
		int[] quads = recorded;
		recorded = null;
		for (int corner = 0; corner < quads.length; corner += Quads.CORNER_INTS) {
			quads[corner] -= x << 11 | y << 27;
			quads[corner + 1] -= z << 11;
		}
		return quads;
	}

	/** Draws what was recorded in another place. */
	void copies(int[] quads, int x, int y, int z) {
		int moveXY = x << 11 | y << 27;
		int moveZ = z << 11;
		for (int from = 0; from < quads.length; from += Quads.INTS) {
			for (int corner = 0; corner < Quads.INTS; corner += Quads.CORNER_INTS) {
				quad[corner] = quads[from + corner] + moveXY;
				quad[corner + 1] = quads[from + corner + 1] + moveZ;
				quad[corner + 2] = quads[from + corner + 2];
				quad[corner + 3] = quads[from + corner + 3];
			}
			store(null);
		}
	}

	/** Same arithmetic as the default method, without the detour over byte buffers and single corners. */
	@Override
	public void putBulkData(PoseStack.Pose pose, BakedQuad baked, float[] brightness, float red, float green, float blue, float alpha,
			int[] lights, int overlay, boolean tinted) {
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
					(int) r & 255 | ((int) g & 255) << 8 | ((int) b & 255) << 16
							| (style.occlusionInAlpha() ? (int) (brightness[i] * 255.0F) : cornerAlpha) << 24,
					Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]), Additions.light(lights[i], data[at + 6]));
		}
		store(PackedQuad.of(baked));
	}

	/** @param color 0xRRGGBB, what all quads get from now on that look at it */
	void tint(int color) {
		red = (color >> 16 & 255) / 255.0F;
		green = (color >> 8 & 255) / 255.0F;
		blue = (color & 255) / 255.0F;
	}

	/**
	 * Somewhere between the blocks.
	 * @param shade and light one value per corner
	 */
	void quad(PackedQuad baked, float x, float y, float z, float[] shade, int[] light) {
		int[] data = baked.quad.getVertices();
		int[] from = baked.corners;
		for (int i = 0; i < 4; i++) {
			int at = i * 8;
			int corner = i * Quads.CORNER_INTS;
			int stored = data[at + 3];
			int here = baked.plain ? light[i] : Additions.light(light[i], data[at + 6]);
			quad[corner] = Quads.position(x + Float.intBitsToFloat(data[at]))
					| Quads.position(y + Float.intBitsToFloat(data[at + 1])) << 16;
			quad[corner + 1] = Quads.position(z + Float.intBitsToFloat(data[at + 2])) | (here & 0xFF) << 16 | (here >> 16 & 0xFF) << 24;
			int color = color(stored, shade[i]);
			quad[corner + 2] = baked.plain || style.occlusionInAlpha() ? color : color & 0xFFFFFF | Additions.alpha(1, stored) << 24;
			quad[corner + 3] = from[corner + 3];
		}
		store(baked);
	}

	/** The same for a block without offset, which only has to be moved. */
	void quad(PackedQuad baked, int x, int y, int z, float[] shade, int[] light) {
		int group = group(layerOf(baked), baked.side);
		note(group, baked);
		int move = x << 5 | y << 15 | z << 25;
		int at = add(group, baked.low + move, baked.high + move);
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
			to[at + corner + 2] = color(from[corner + 2], shade[i]);
			to[at + corner + 3] = from[corner + 3];
		}
		pair(group);
	}

	private int color(int stored, float shade) {
		int alpha = 255;
		if (style.occlusionInAlpha()) {
			alpha = (int) (shade * 255);
			shade = brightness;
		}
		int r = (int) ((stored & 255) * shade * red);
		int g = (int) ((stored >> 8 & 255) * shade * green);
		int b = (int) ((stored >> 16 & 255) * shade * blue);
		return r & 255 | (g & 255) << 8 | (b & 255) << 16 | alpha << 24;
	}

	private int layerOf(PackedQuad baked) {
		return layer == Layer.MIPPED && baked.opaque ? Layer.SOLID : layer;
	}

	private static int group(int layer, int side) {
		return layer < Layer.OPAQUE ? layer * Quads.SIDES + side : layer == Layer.TRANSLUCENT ? Mesh.TRANSLUCENT : Mesh.TRIPWIRE;
	}

	/**
	 * Makes room for one more.
	 * @return where, or -1 if there are too many
	 */
	private int add(int group, int low, int high) {
		int count = counts[group];
		if (count == QuadPacker.MOST) {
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

	private void note(int group, PackedQuad baked) {
		if (group < Quads.SIDES && !(closed && baked != null && baked.whole)) {
			leaks |= 1 << group;
		}
	}

	private void store(PackedQuad baked) {
		int layer = baked == null ? this.layer : layerOf(baked);
		int group = group(layer, layer < Layer.OPAQUE ? Quads.side(quad, 0) : 0);
		note(group, baked);
		sheer |= group != Mesh.TRANSLUCENT && Quads.isSheer(quad);
		int at = add(group, Quads.low(quad, 0), Quads.high(quad, 0));
		if (at >= 0) {
			System.arraycopy(quad, 0, groups[group], at, Quads.INTS);
			pair(group);
		}
	}

	private void pair(int group) {
		if (group < Quads.SIDES || marks != null) {
			return;
		}
		int last = (counts[group] - 1) * Quads.INTS;
		QuadPairs.disguise(groups[group], last);
		int kind = QuadPairs.kind(group);
		if (kind != QuadPairs.NONE && last > 0 && pairing && QuadPairs.join(groups[group], last, kind)) {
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
		mesh.sheer = sheer;
		sheer = false;
		if (total == 0) {
			return;
		}
		int translucent = mesh.counts[Mesh.TRANSLUCENT];
		if (translucent > 1 && TranslucentOrder.dependsOnCamera(groups[Mesh.TRANSLUCENT], translucent)) {
			mesh.sortable = Arrays.copyOf(groups[Mesh.TRANSLUCENT], translucent * Quads.INTS);
			var order = TranslucentOrder.sort(mesh.sortable, groups[Mesh.TRANSLUCENT], translucent, cameraX, cameraY, cameraZ);
			if (marks != null) {
				mesh.sortableMarks = Arrays.copyOf(marks[Mesh.TRANSLUCENT], translucent);
				System.arraycopy(TranslucentOrder.sort(mesh.sortableMarks, order), 0, marks[Mesh.TRANSLUCENT], 0, translucent);
			}
		} else if (translucent > 0 && marks != null) {
			mesh.up = TranslucentOrder.upFirst(groups[Mesh.TRANSLUCENT], marks[Mesh.TRANSLUCENT], translucent);
		}
		packer.start(total, marks != null);
		var bounds = new Bounds();
		for (int group = 0; group < Mesh.GROUPS; group++) {
			int count = counts[group];
			if (count == 0) {
				continue;
			}
			bounds.add(extents[group], count);
			int[] own = marks == null ? null : marks[group];
			if (group >= Mesh.TRANSLUCENT) {
				packer.add(groups[group], own, count);
			} else {
				mesh.counts[group] = packer.add(groups[group], extents[group], own, count, group % Quads.SIDES);
			}
		}
		Arrays.fill(counts, 0);
		mesh.total = packer.length;
		mesh.quads = copy(packer.quads, mesh.total * Quads.INTS);
		mesh.boxes = copy(packer.boxes, 2 * mesh.opaque());
		mesh.marks = marks == null ? null : copy(packer.marks, mesh.total);
		mesh.low = bounds.low();
		mesh.high = bounds.high();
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

		void add(int[] extents, int count) {
			for (int i = 0; i < count; i++) {
				int low = extents[2 * i];
				int high = extents[2 * i + 1];
				x0 = Math.min(x0, low & 1023);
				y0 = Math.min(y0, low >> 10 & 1023);
				z0 = Math.min(z0, low >> 20 & 1023);
				x1 = Math.max(x1, high & 1023);
				y1 = Math.max(y1, high >> 10 & 1023);
				z1 = Math.max(z1, high >> 20 & 1023);
			}
		}

		int low() {
			return x0 >> 3 | y0 >> 3 << 8 | z0 >> 3 << 16;
		}

		int high() {
			return x1 + 7 >> 3 | y1 + 7 >> 3 << 8 | z1 + 7 >> 3 << 16;
		}
	}
}
