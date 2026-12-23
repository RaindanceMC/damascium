package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import de.raindancer118.damascium.platform.Platform;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * What every way to draw the terrain shares: the geometry of all sections in one buffer on the graphics card, and the draws for everything
 * in view, worked out by the processor.
 */
abstract class Card {
	/** Two gigabytes of them. */
	private static final int MOST_QUADS = Integer.getInteger("damascium.mostQuads", 1 << 25);
	/** Where a block of quads is, as four numbers. */
	static final int BLOCK_BYTES = 16;
	static final String[] ALPHA_TEST = {"OPAQUE", "ALPHA_TEST 0.5", "ALPHA_TEST 0.1"};
	/** Distant Horizons blends what is there before the last opaque layer into its own picture, so with it that layer waits for its turn. */
	static final int AT_ONCE = Platform.isLoaded("distanthorizons") ? Layer.CUTOUT : Layer.OPAQUE;
	/** Beyond the texture units Minecraft keeps track of. */
	private static final int HULL_BEGIN_UNIT = 12;
	private static final int HULL_END_UNIT = 13;

	/** Quads per slot in the last world. The next one starts with as much memory, growing step by step holds up the chunks. */
	private static float density;

	private final int slots;
	/** How many quads there can be, less if the shaders could not reach them all. */
	final int most;
	final Arena arena;
	final Corners corners;
	final Buffer blocks;
	Buffer indices;
	private int indexedQuads;
	final int vertexArray;
	/** Whole runs of quads, one program per layer. null with shader packs, like all sights. */
	private final Program[] plain;
	final InView inView;
	private final Glance glance;
	private final InView.Sight opaqueInView;
	private final InView.Sight blendedInView;
	final int[] drawCounts = new int[Layer.COUNT];

	Reach.Result reach;
	int opaqueCount;
	int translucentCount;
	int[] listed = {};
	int[] listedBlended = {};
	/** The first ones of the list are enough while the eye stays in its section. */
	int nearCount;
	private int[] nearBlended = {};
	boolean near;
	Vector3f eye = new Vector3f();

	/** Something came or went since the last frame. */
	boolean changed = true;
	boolean sameView;
	final Vector4f[] planes = new Vector4f[6];
	final Matrix4f matrix = new Matrix4f();
	private final Matrix4f product = new Matrix4f();
	private final Matrix4f lastMatrix = new Matrix4f();
	private Vec3 lastCamera = Vec3.ZERO;
	private int lastWidth;
	private int lastHeight;

	/** @param most how many quads the shaders can reach. @param looks whether it ever draws without asking the graphics card what is visible */
	Card(Grid grid, long most, int vertexArray, boolean looks) {
		slots = grid.slots();
		this.most = (int) Math.min(MOST_QUADS, Math.min(most, Corners.most())) / Quads.BLOCK * Quads.BLOCK;
		this.vertexArray = vertexArray;
		arena = Arena.of(density * slots, this.most);
		corners = new Corners(arena.capacity(), this.most);
		blocks = new Buffer((long) arena.capacity() / Quads.BLOCK * BLOCK_BYTES);
		plain = looks ? programs() : null;
		inView = looks ? new InView(slots) : null;
		glance = looks ? new Glance(grid) : null;
		opaqueInView = looks ? inView.new Sight() : null;
		blendedInView = looks ? inView.new Sight() : null;
		for (int i = 0; i < planes.length; i++) {
			planes[i] = new Vector4f();
		}
	}

	static Program[] programs() {
		var programs = new Program[Layer.COUNT];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			programs[layer] = terrain(pairs(layer), ALPHA_TEST[layer]);
		}
		programs[Layer.TRANSLUCENT] = terrain("WATER");
		programs[Layer.TRIPWIRE] = programs[Layer.CUTOUT];
		return programs;
	}

	/** Which quads of a layer may stand for both sides of a plane. */
	static String pairs(int layer) {
		return layer == Layer.SOLID ? "SINGLE" : "FLOWERS";
	}

	static Program terrain(String... defines) {
		return Program.draw("terrain", Stream.of(Corners.DEFINES, defines).flatMap(Stream::of).toArray(String[]::new));
	}

	/** All quads share one index pattern, which has to be as long as the longest run. */
	final void index(int most) {
		indexedQuads = most;
		var data = MemoryUtil.memAllocInt(most * 6);
		for (int i = 0; i < most; i++) {
			int first = i * 4;
			data.put(first).put(first + 1).put(first + 2).put(first + 2).put(first + 3).put(first);
		}
		data.flip();
		if (indices != null) {
			indices.delete();
		}
		indices = new Buffer(24L * most);
		indices.write(0, MemoryUtil.memByteBuffer(data));
		MemoryUtil.memFree(data);
		connect();
	}

	/** Tells the vertex arrays where the corners and the indices are now. */
	abstract void connect();

	/** The arena got larger, what belongs to its quads has to follow. */
	void grow(long capacity) {
		corners.buffer.ensure(capacity * Quads.BYTES, true);
		blocks.ensure(capacity / Quads.BLOCK * BLOCK_BYTES, true);
	}

	/** @return false if there is no room left for it */
	boolean store(Section section, Mesh mesh) {
		int count = Quads.whole(mesh.total);
		int start = arena.take(count);
		if (start < 0) {
			arena.grow(Arena.grown(arena.capacity(), count, corners.buffer.growsInPlace(), most));
			grow(arena.capacity());
			connect();
			start = arena.take(count);
			if (start < 0) {
				return false;
			}
		}
		if (mesh.total > indexedQuads) {
			index(Math.max(mesh.total, 2 * indexedQuads));
		}
		section.base = start;
		corners.buffer.write((long) start * Quads.BYTES, mesh.quads);
		changed |= isInView(section);
		return true;
	}

	/** Writes for the first quads of a section where it is. */
	final void place(Section section, int quads) {
		if (quads == 0) {
			return;
		}
		int used = Quads.whole(quads) / Quads.BLOCK;
		try (var stack = MemoryStack.stackPush()) {
			var place = used <= 256 ? stack.malloc(used * BLOCK_BYTES) : MemoryUtil.memAlloc(used * BLOCK_BYTES);
			for (int i = 0; i < used; i++) {
				place.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(0);
			}
			blocks.write((long) section.base / Quads.BLOCK * BLOCK_BYTES, place.flip());
			if (used > 256) {
				MemoryUtil.memFree(place);
			}
		}
	}

	void describe(Section section, Mesh mesh) {
		changed |= isInView(section);
		if (inView != null) {
			inView.describe(section.slot, section.x << 4, section.y << 4, section.z << 4, mesh.low, mesh.high, section.base, mesh.counts);
		}
	}

	void free(Section section) {
		if (inView != null) {
			inView.forget(section.slot);
		}
		arena.give(section.base, Quads.whole(section.total));
		changed |= isInView(section);
	}

	void replace(int start, int[] data, int[] newMarks) {
		replace(corners.buffer, (long) start * Quads.BYTES, data);
	}

	static void replace(Buffer buffer, long offset, int[] data) {
		var copy = MemoryUtil.memAlloc(4 * data.length);
		copy.asIntBuffer().put(data);
		buffer.write(offset, copy);
		MemoryUtil.memFree(copy);
	}

	/** Holes in textures moved, so other quads may be visible through them. */
	void texturesChanged() {
		changed = true;
	}

	void choose(Reach.Result reach, byte[] content, Section[] all) {
		this.reach = reach;
		listed = reach.opaque(content);
		listedBlended = reach.translucent(content);
		changed = true;
		nearCount = reach.countNear(listed);
		nearBlended = reach.near(listedBlended);
		opaqueCount = listed.length;
		translucentCount = listedBlended.length;
	}

	/** Before the terrain of a frame is drawn. */
	void look(Matrix4f view, Matrix4f projection, Vec3 camera) {
		projection.mul(view, matrix);
		for (int i = 0; i < 6; i++) {
			matrix.frustumPlane(i, planes[i]);
		}
		eye = Lens.eye(matrix);
		near = reach != null && reach.isIn(camera.x + eye.x, camera.y + eye.y, camera.z + eye.z);
		sameView = isLastView(matrix, camera);
	}

	private boolean isLastView(Matrix4f matrix, Vec3 camera) {
		var target = Minecraft.getInstance().getMainRenderTarget();
		boolean same = matrix.equals(lastMatrix) && camera.equals(lastCamera) && target.width == lastWidth && target.height == lastHeight;
		lastMatrix.set(matrix);
		lastCamera = camera;
		lastWidth = target.width;
		lastHeight = target.height;
		return same;
	}

	/** @return whether the section touches the last view, however far its faces reach out of it */
	boolean isInView(Section section) {
		float x = (float) ((section.x << 4) - lastCamera.x) - 8;
		float y = (float) ((section.y << 4) - lastCamera.y) - 8;
		float z = (float) ((section.z << 4) - lastCamera.z) - 8;
		return InView.isInView(planes, planes.length, x, y, z, x + 32, y + 32, z + 32);
	}

	abstract void drawOpaque(Matrix4f view, Matrix4f projection, Vec3 camera);

	/** The last opaque layer, if it had to wait. */
	abstract void drawLeftovers(Matrix4f view, Matrix4f projection, Vec3 camera);

	abstract void drawBlended(RenderType type, int layer, Matrix4f view, Matrix4f projection, Vec3 camera);

	/** Draws what {@link #lookAround} found for one layer. */
	abstract void drawRuns(int layer);

	/** Lemma 14: all quads in view, hidden or not. @return how many draws that may take, see {@link #sight} */
	final int lookAround(Vec3 camera) {
		int[] blended = near ? nearBlended : listedBlended;
		var glance = near && this.glance.look(reach, planes, camera, eye) ? this.glance : null;
		opaqueInView.look(listed, near ? nearCount : listed.length, planes, camera, eye, glance);
		blendedInView.look(blended, blended.length, planes, camera, eye, glance);
		int most = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			most += sight(layer).most(layer);
		}
		return Math.max(1, most);
	}

	final InView.Sight sight(int layer) {
		return layer < Layer.OPAQUE ? opaqueInView : blendedInView;
	}

	final void drawInView(int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		for (int layer = from; layer < to; layer++) {
			if (drawCounts[layer] == 0) {
				continue;
			}
			types[layer].setupRenderState();
			prepare(plain[layer], view, projection, camera);
			bindVertexArray(vertexArray);
			drawRuns(layer);
			types[layer].clearRenderState();
		}
	}

	/** Everything a layer that blends needs but the draws. */
	final void prepareBlended(int layer, Matrix4f view, Matrix4f projection, Vec3 camera) {
		var hulls = layer == Layer.TRANSLUCENT ? Hulls.now() : null;
		if (hulls == null) {
			prepare(plain[layer], view, projection, camera);
		} else {
			var program = terrain("WATER", "HULLS");
			prepare(program, view, projection, camera);
			program.set("HullBegin", HULL_BEGIN_UNIT);
			program.set("HullEnd", HULL_END_UNIT);
			Texels.show(HULL_BEGIN_UNIT, GL11C.GL_TEXTURE_2D, hulls.begin());
			Texels.show(HULL_END_UNIT, GL11C.GL_TEXTURE_2D, hulls.end());
		}
		bindVertexArray(vertexArray);
	}

	/** Splits the camera position, so distant coordinates keep their precision. */
	static void place(Program program, Vec3 camera) {
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set("CameraBlock", x, y, z);
		program.set("CameraOffset", (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
	}

	void prepare(Program program, Matrix4f view, Matrix4f projection, Vec3 camera) {
		program.use();
		program.set("ViewProjection", projection.mul(view, product));
		var depth = Lens.depthOf(projection);
		program.set("DepthOf", depth[0], depth[1]);
		place(program, camera);
		program.set("Eye", eye.x, eye.y, eye.z);
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("ColorModulator", RenderSystem.getShaderColor());
		corners.bind(program, 0, "Corners");
		program.set("Sampler0", 0);
		program.set("Sampler2", 2);
		for (int unit : new int[]{2, 0}) {
			RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + unit);
			RenderSystem.bindTexture(RenderSystem.getShaderTexture(unit));
		}
	}

	static void bindVertexArray(int id) {
		GlStateManager._glBindVertexArray(id);
	}

	/** Leaves the state the way Minecraft expects it after a draw of its own. */
	static void release() {
		GlStateManager._glUseProgram(0);
		ShaderInstanceAccessor.damascium$setLastProgram(-1);
		GlStateManager._glBindVertexArray(0);
		BufferUploader.invalidate();
	}

	int quads() {
		return arena.used();
	}

	long bytes() {
		return buffers().mapToLong(Buffer::size).sum();
	}

	Stream<Buffer> buffers() {
		return Stream.of(corners.buffer, blocks, indices);
	}

	void delete() {
		density = (float) arena.used() / slots;
		buffers().forEach(Buffer::delete);
		corners.delete();
		GL30C.glDeleteVertexArrays(vertexArray);
	}
}
