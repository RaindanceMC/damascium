package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import java.util.Arrays;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.joml.Matrix4f;

/**
 * Takes what the blocks of a section consist of and stores it packed. {@link BlockMesher} hands over whole quads. Minecraft's own renderers
 * and those of other mods write corner by corner like into any other buffer.
 */
final class MeshSink implements VertexConsumer {
	private static final int[] NOTHING = {};
	/** Integers per corner of a {@link BakedQuad}. */
	private static final int BAKED_CORNER = 8;

	private final QuadStore store = new QuadStore();
	private MeshStyle style = MeshStyle.MINECRAFT;
	private int layer;
	private int mark;
	/** Whether the block at hand is full and nothing can be seen through it. */
	private boolean isClosed;
	/** See {@link Mesh#leaks}. */
	private int leaks;
	/** See {@link Mesh#sheer}. */
	private boolean isSheer;

	/** What darkens the next quad besides the occlusion of its corners. Only used if that goes into the alpha. */
	float brightness = 1;
	private float red = 1;
	private float green = 1;
	private float blue = 1;

	/** The quad at hand, and how many of its corners have been started. */
	private final int[] quad = new int[Quads.INTS];
	private int corners;
	private float x;
	private float y;
	private float z;
	private int color = -1;
	private float u;
	private float v;
	private int light;
	/** Quads made of single corners, see {@link #record}. Null if nobody wants to know. */
	private int[] recorded;

	void start(MeshStyle style) {
		this.style = style;
		recorded = null;
		store.start(style.marks());
	}

	/** What comes next belongs to this layer. */
	void begin(int layer) {
		finishCorner();
		corners = 0;
		this.layer = layer;
	}

	/** @param isClosed whether what comes next is a full block that nothing can be seen through */
	void closed(boolean isClosed) {
		this.isClosed = isClosed;
	}

	/** A full block has a hole. */
	void leak() {
		leaks = (1 << Quads.SIDES) - 1;
	}

	void mark(int mark) {
		// The last quad of the block before may still be waiting for its end
		finishCorner();
		this.mark = mark;
	}

	/** @param color 0xRRGGBB, what all quads get from now on that look at it */
	void tint(int color) {
		red = (color >> 16 & 255) / 255.0F;
		green = (color >> 8 & 255) / 255.0F;
		blue = (color & 255) / 255.0F;
	}

	/** Hands the collected quads over and starts from scratch. */
	void finish(Mesh mesh, float cameraX, float cameraY, float cameraZ) {
		begin(0);
		mesh.leaks = leaks;
		mesh.sheer = isSheer;
		leaks = 0;
		isSheer = false;
		store.pack(mesh, cameraX, cameraY, cameraZ);
	}

	/**
	 * Adds a quad of a model somewhere between the blocks.
	 *
	 * @param shade and light one value per corner
	 */
	void quad(PackedQuad baked, float x, float y, float z, float[] shade, int[] light) {
		int[] data = baked.quad.getVertices();
		int[] from = baked.corners;
		for (int i = 0; i < 4; i++) {
			int at = i * BAKED_CORNER;
			int corner = i * Quads.CORNER_INTS;
			int stored = data[at + 3];
			int here = baked.plain ? light[i] : Additions.light(light[i], data[at + 6]);
			quad[corner] = Quads.position(x + Float.intBitsToFloat(data[at]))
					| Quads.position(y + Float.intBitsToFloat(data[at + 1])) << 16;
			quad[corner + 1] = Quads.position(z + Float.intBitsToFloat(data[at + 2])) | packedLight(here);
			int color = color(stored, shade[i]);
			quad[corner + 2] = baked.plain || style.occlusionInAlpha() ? color : color & 0xFFFFFF | Additions.alpha(1, stored) << 24;
			quad[corner + 3] = from[corner + 3];
		}
		store(baked);
	}

	/** The same for a block without offset, which only has to be moved. */
	void quad(PackedQuad baked, int x, int y, int z, float[] shade, int[] light) {
		int group = group(layerOf(baked), baked.side);
		noteLeak(group, baked);
		int move = x << 5 | y << 15 | z << 25;
		int at = store.add(group, baked.low + move, baked.high + move, mark);
		if (at < 0) {
			return;
		}
		int[] to = store.quads(group);
		int[] from = baked.corners;
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
		for (int i = 0; i < 4; i++) {
			int corner = i * Quads.CORNER_INTS;
			to[at + corner] = from[corner] + moveXY;
			to[at + corner + 1] = from[corner + 1] + moveZ | packedLight(light[i]);
			to[at + corner + 2] = color(from[corner + 2], shade[i]);
			to[at + corner + 3] = from[corner + 3];
		}
		store.added(group);
	}

	/** Same arithmetic as the default method, without the detour over byte buffers and single corners. */
	@Override
	public void putBulkData(PoseStack.Pose pose, BakedQuad baked, float[] brightness, float red, float green, float blue, float alpha,
			int[] lights, int overlay, boolean tinted) {
		finishCorner();
		corners = 0;
		int[] data = baked.getVertices();
		Matrix4f matrix = pose.pose();
		for (int i = 0; i < 4; i++) {
			int at = i * BAKED_CORNER;
			float px = Float.intBitsToFloat(data[at]);
			float py = Float.intBitsToFloat(data[at + 1]);
			float pz = Float.intBitsToFloat(data[at + 2]);
			int stored = data[at + 3];
			float shade = style.occlusionInAlpha() ? 1 : brightness[i];
			int color = tinted ? shaded(stored, shade, red, green, blue) : shaded(shade, red, green, blue);
			int cornerAlpha = style.occlusionInAlpha() ? (int) (brightness[i] * 255.0F)
					: tinted ? Additions.alpha(alpha, stored) : (int) (alpha * 255.0F);
			Quads.corner(quad, i * Quads.CORNER_INTS,
					matrix.m00() * px + matrix.m10() * py + matrix.m20() * pz + matrix.m30(),
					matrix.m01() * px + matrix.m11() * py + matrix.m21() * pz + matrix.m31(),
					matrix.m02() * px + matrix.m12() * py + matrix.m22() * pz + matrix.m32(),
					color | cornerAlpha << 24,
					Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]), Additions.light(lights[i], data[at + 6]));
		}
		store(PackedQuad.of(baked));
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

	/** From now on keeps the quads that are made of single corners. */
	void record(boolean on) {
		recorded = on ? NOTHING : null;
	}

	/** @return the quads since {@link #record}, moved from this block to the first one */
	int[] recorded(int x, int y, int z) {
		begin(layer);
		int[] quads = recorded;
		recorded = null;
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
		for (int corner = 0; corner < quads.length; corner += Quads.CORNER_INTS) {
			quads[corner] -= moveXY;
			quads[corner + 1] -= moveZ;
		}
		return quads;
	}

	/** Adds what was recorded in another place. */
	void copies(int[] quads, int x, int y, int z) {
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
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

	/** @param baked where the quad at hand comes from, null if nobody knows */
	private void store(PackedQuad baked) {
		int layer = baked == null ? this.layer : layerOf(baked);
		int group = group(layer, layer < Layer.OPAQUE ? Quads.side(quad, 0) : 0);
		noteLeak(group, baked);
		isSheer |= group != Mesh.TRANSLUCENT && Quads.isSheer(quad);
		int at = store.add(group, Quads.low(quad, 0), Quads.high(quad, 0), mark);
		if (at >= 0) {
			System.arraycopy(quad, 0, store.quads(group), at, Quads.INTS);
			store.added(group);
		}
	}

	private void noteLeak(int group, PackedQuad baked) {
		if (group < Quads.SIDES && !(isClosed && baked != null && baked.whole)) {
			leaks |= 1 << group;
		}
	}

	private int layerOf(PackedQuad baked) {
		return layer == Layer.MIPPED && baked.opaque ? Layer.SOLID : layer;
	}

	private static int group(int layer, int side) {
		return layer < Layer.OPAQUE ? layer * Quads.SIDES + side : layer == Layer.TRANSLUCENT ? Mesh.TRANSLUCENT : Mesh.TRIPWIRE;
	}

	/** So many whole blocks in the units of {@link Quads#position}, where the first two coordinates share a number. */
	private static int moveXY(int x, int y) {
		return x << 11 | y << 27;
	}

	private static int moveZ(int z) {
		return z << 11;
	}

	/**
	 * @param light packed like Minecraft does it.
	 * @return the upper half of a corner's second number
	 */
	private static int packedLight(int light) {
		return (light & 0xFF) << 16 | (light >> 16 & 0xFF) << 24;
	}

	private int color(int stored, float shade) {
		return style.occlusionInAlpha() ? shaded(stored, brightness, red, green, blue) | (int) (shade * 255) << 24
				: shaded(stored, shade, red, green, blue) | 255 << 24;
	}

	/** @return stored times shade times tint, without alpha. In this order, because the rounding depends on it */
	private static int shaded(int stored, float shade, float red, float green, float blue) {
		int r = (int) ((stored & 255) * shade * red);
		int g = (int) ((stored >> 8 & 255) * shade * green);
		int b = (int) ((stored >> 16 & 255) * shade * blue);
		return r & 255 | (g & 255) << 8 | (b & 255) << 16;
	}

	/** The same for white, which Minecraft multiplies in last. */
	private static int shaded(float shade, float red, float green, float blue) {
		int r = (int) (shade * red * 255.0F);
		int g = (int) (shade * green * 255.0F);
		int b = (int) (shade * blue * 255.0F);
		return r & 255 | (g & 255) << 8 | (b & 255) << 16;
	}
}
