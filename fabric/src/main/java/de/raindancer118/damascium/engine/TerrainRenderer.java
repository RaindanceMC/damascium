package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Keeps the geometry of all sections in one large buffer on the graphics card and draws it.
 *
 * <p>What is here is what both ways to draw have in common: storing meshes, setting up the shaders, and the draws for everything in view,
 * which the processor writes. {@link LegacyRenderer} has nothing but those. {@link ComputeRenderer} lets the graphics card find out what is
 * hidden, and only falls back on them where little is.
 */
abstract class TerrainRenderer {
	/** Four numbers per block of quads: the origin of its section, and one that fills up. */
	static final int ORIGIN_BYTES = 16;
	/**
	 * Layers from this one on are drawn after Minecraft's turn for the last opaque one. Distant Horizons blends what is there before into
	 * its own picture, and that must not include plants. Without it no layer has to wait.
	 */
	static final int FIRST_DEFERRED = Platform.isLoaded("distanthorizons") ? Layer.CUTOUT : Layer.OPAQUE;
	private static final int MOST_QUADS = Integer.getInteger("damascium.mostQuads", 1 << 28);
	/** Up to so many origins fit on the stack. */
	private static final int STACK_ORIGINS = 256;
	/** More than what rounding can do to a distance, in blocks. */
	private static final float FOG_MARGIN = 0.05F;
	/** Beyond the texture units Minecraft keeps track of. */
	private static final int HULL_BEGIN_UNIT = 12;
	private static final int HULL_END_UNIT = 13;
	/** What {@link ViewReach} may take per slot, about seven times what it does once Java has translated it. */
	private static final long REACH_NANOS_PER_SLOT = 25;

	/** Quads per slot in the last world. The next one starts with as much memory, growing step by step holds up the chunks. */
	private static float lastDensity;
	private static int lastCapacityLimit;

	private final int slots;

	// The geometry

	/** How many quads there can be, less if the shaders could not reach them all. */
	final int capacityLimit;
	/** See {@link CornerViews#pages(int)}. */
	final int pages;
	/** Who has which part of {@link #corners}. */
	final Arena arena;
	final CornerViews corners;
	/** Where in the world each block of quads belongs. */
	final Buffer origins;
	Buffer indices;
	private int indexedQuads;
	final int vertexArray;
	final SectionIds ids = new SectionIds();
	/** Some quad outside of the translucent layer has less than full alpha. Minecraft has none like that, other mods may. */
	private boolean isAnySheer;

	// What may be drawn: the sections in reach of the eye, by their ids

	Reachable reach;
	int[] opaque = {};
	int[] translucent = {};
	/** The first ones of {@link #opaque} are enough while the eye stays in its section, and these of the others. */
	int nearCount;
	private int[] nearTranslucent = {};
	/** The eye is still in the section that the search began in. */
	boolean isNear;
	/** Something came or went since the last frame. */
	boolean isChanged = true;

	// The frame at hand

	final ViewFrustum frustum = new ViewFrustum();
	/** The view is the one of the last frame. */
	boolean isSameView;
	private final Matrix4f product = new Matrix4f();

	// Draws for everything in view, null with a shader pack

	/** The parts of the {@link Mood} that the programs are for. */
	int mood = Mood.now().parts();
	Program[] programs;
	/** The same for sections in front of the fog. See docs/PROOF.md, lemma 39. */
	private Program[] fogFreePrograms;
	private final DrawTable drawTable;
	private final SectionsInView opaqueInView;
	private final SectionsInView translucentInView;
	private final ViewReach viewReach;
	private final Backoff viewReachPause;
	/** Draws per layer. */
	final int[] drawCounts = new int[Layer.COUNT];
	/** How many of them are in front of the fog, those come first. */
	private final int[] fogFreeCounts = new int[Layer.COUNT];
	/** How far away sections could be to count as in front of the fog. */
	private float countedFogFreeDistance;

	/**
	 * @param reachable how many quads the shaders can reach
	 * @param drawsInView whether there are draws for everything in view. Shader packs bring programs of their own, which know one page
	 */
	TerrainRenderer(Grid grid, long reachable, int vertexArray, boolean drawsInView) {
		slots = grid.slots();
		this.vertexArray = vertexArray;
		pages = drawsInView ? CornerViews.pages(grid.distance) : 1;
		capacityLimit = capacityLimit(Math.min(reachable, CornerViews.most(pages)));
		makeRoom(capacityLimit);
		arena = Arena.of(lastDensity * slots, Buffer.canGrow(), capacityLimit);
		corners = new CornerViews(arena.capacity(), capacityLimit, pages);
		origins = new Buffer((long) arena.capacity() / Quads.BLOCK * ORIGIN_BYTES);
		if (drawsInView) {
			fetchPrograms();
		}
		drawTable = drawsInView ? new DrawTable() : null;
		opaqueInView = drawsInView ? new SectionsInView(drawTable) : null;
		translucentInView = drawsInView ? new SectionsInView(drawTable) : null;
		viewReach = drawsInView ? new ViewReach(grid) : null;
		viewReachPause = new Backoff(REACH_NANOS_PER_SLOT * slots);
	}

	/** The driver compiles them if nobody had this mood before. */
	void fetchPrograms() {
		programs = TerrainPrograms.ofAllLayers(pages, mood);
		fogFreePrograms = TerrainPrograms.ofOpaqueLayers(pages, mood, "CLEAR");
	}

	private static int capacityLimit(long reachable) {
		long bytes = Buffer.reservable(Math.min(MOST_QUADS, reachable) * Quads.BYTES);
		return (int) (bytes / Quads.BYTES) / Quads.BLOCK * Quads.BLOCK;
	}

	/** What the last engine left is only of use for the same size, and there may not be room for both. */
	private static void makeRoom(int capacityLimit) {
		if (capacityLimit != lastCapacityLimit) {
			Buffer.deleteRecycled();
			lastCapacityLimit = capacityLimit;
		}
	}

	/** All quads share one index pattern, which has to be as long as the longest run. */
	final void writeIndices(int quads) {
		indexedQuads = quads;
		if (indices != null) {
			indices.delete();
		}
		indices = quadIndices(quads);
		attachBuffers();
	}

	/** @return two triangles for each of so many quads */
	static Buffer quadIndices(int quads) {
		var data = MemoryUtil.memAllocInt(quads * 6);
		for (int i = 0; i < quads; i++) {
			int first = i * 4;
			data.put(first).put(first + 1).put(first + 2).put(first + 2).put(first + 3).put(first);
		}
		data.flip();
		var buffer = new Buffer(24L * quads);
		buffer.write(0, MemoryUtil.memByteBuffer(data));
		MemoryUtil.memFree(data);
		return buffer;
	}

	/** Tells the vertex arrays where the corners and the indices are now. */
	abstract void attachBuffers();

	/** Goes on with the programs of another shader pack, see {@link Engine#keepsUp}. */
	void follow(TerrainPasses next) {}

	/**
	 * Copies a mesh into the buffer. {@link #show} makes it visible.
	 * @return false if there is no room left for it
	 */
	boolean store(Section section, Mesh mesh) {
		int count = Quads.whole(mesh.total);
		int start = arena.take(count);
		if (start < 0) {
			start = growAndTake(count);
			if (start < 0) {
				return false;
			}
		}
		if (mesh.total > indexedQuads) {
			writeIndices(Math.max(mesh.total, 2 * indexedQuads));
		}
		isAnySheer |= mesh.sheer;
		section.base = start;
		corners.buffer.write((long) start * Quads.BYTES, mesh.quads);
		isChanged |= isInView(section);
		return true;
	}

	/** @return -1 if there is no room left */
	private int growAndTake(int count) {
		if (!VideoMemory.hasRoom(bytes())) {
			return -1;
		}
		arena.grow(Arena.grown(arena.capacity(), count, corners.buffer.growsInPlace(), capacityLimit));
		grow(arena.capacity());
		attachBuffers();
		return arena.take(count);
	}

	/** The arena got larger, what belongs to its quads has to follow. */
	void grow(long capacity) {
		corners.buffer.ensure(capacity * Quads.BYTES, true);
		origins.ensure(capacity / Quads.BLOCK * ORIGIN_BYTES, true);
	}

	/** Everything is built. Gives back the memory that turned out not to be needed. */
	final void becameIdle() {
		if (corners.buffer.growsInPlace()) {
			arena.shrink(arena.enough());
			shrink(arena.capacity());
		}
	}

	void shrink(long capacity) {
		corners.buffer.shrink(capacity * Quads.BYTES);
	}

	/** Writes where the first quads of a section belong. */
	final void writeOrigins(Section section, int quads) {
		if (quads == 0) {
			return;
		}
		int blocks = Quads.whole(quads) / Quads.BLOCK;
		try (var stack = MemoryStack.stackPush()) {
			boolean isSmall = blocks <= STACK_ORIGINS;
			var data = isSmall ? stack.malloc(blocks * ORIGIN_BYTES) : MemoryUtil.memAlloc(blocks * ORIGIN_BYTES);
			for (int i = 0; i < blocks; i++) {
				data.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(0);
			}
			origins.write((long) section.base / Quads.BLOCK * ORIGIN_BYTES, data.flip());
			if (!isSmall) {
				MemoryUtil.memFree(data);
			}
		}
	}

	/** What was stored for the section gets drawn from the next list on, or from now on if the last one names it already. */
	final void show(Section section, Mesh mesh) {
		isChanged |= isInView(section);
		if (mesh.total == 0) {
			removed(section);
			return;
		}
		if (section.id < 0) {
			ids.assign(section);
		}
		describe(section, mesh);
	}

	/** Notes where the quads of a section are, and which of them. */
	void describe(Section section, Mesh mesh) {
		if (drawTable != null) {
			drawTable.describe(section.id, section.slot, section.x << 4, section.y << 4, section.z << 4, mesh.low, mesh.high,
					section.base, mesh.counts);
		}
	}

	/** The section has nothing to draw any more. The list may name it for some more frames. */
	final void removed(Section section) {
		if (section.id >= 0) {
			forget(section.id);
			ids.release(section);
		}
	}

	/** Undoes {@link #describe}. */
	void forget(int id) {}

	/** Gives back the memory of a section. */
	void free(Section section) {
		if (drawTable != null) {
			drawTable.forget(section.id);
		}
		arena.give(section.base, Quads.whole(section.total));
		isChanged |= isInView(section);
	}

	/** Puts the quads of a translucent layer into another order. */
	void replace(int start, int[] quads, int[] marks) {
		write(corners.buffer, (long) start * Quads.BYTES, quads);
	}

	static void write(Buffer buffer, long offset, int[] data) {
		var copy = MemoryUtil.memAlloc(4 * data.length);
		copy.asIntBuffer().put(data);
		buffer.write(offset, copy);
		MemoryUtil.memFree(copy);
	}

	/**
	 * A new search is done.
	 * @param content per slot what is in it, see {@link Grid#content}
	 */
	void list(Reachable reach, byte[] content, Section[] sections) {
		this.reach = reach;
		int[] opaqueSlots = reach.opaque(content);
		int[] translucentSlots = reach.translucent(content);
		opaque = SectionIds.of(opaqueSlots, sections);
		translucent = SectionIds.of(translucentSlots, sections);
		nearCount = reach.countNear(opaqueSlots);
		nearTranslucent = SectionIds.of(reach.near(translucentSlots), sections);
		ids.reuseReleased();
		isChanged = true;
	}

	/** Holes in textures moved, so other quads may be visible through them. */
	void texturesChanged() {
		isChanged = true;
	}

	/** @return what the terrain throws shadows from right now, null without shadows and if everything counts for them */
	ShadowLight light() {
		return null;
	}

	/** Before the terrain of a frame is drawn. */
	void startFrame(Viewpoint viewpoint) {
		isSameView = frustum.update(viewpoint, Minecraft.getInstance().getMainRenderTarget());
		var camera = viewpoint.camera();
		var eye = frustum.eye;
		isNear = reach != null && reach.isIn(camera.x + eye.x, camera.y + eye.y, camera.z + eye.z);
		if (programs != null && mood != Mood.now().parts()) {
			mood = Mood.now().parts();
			isChanged = true;
			fetchPrograms();
		}
	}

	final boolean isInView(Section section) {
		return frustum.touches(section);
	}

	/** Draws the opaque layers before {@link #FIRST_DEFERRED}. */
	abstract void drawOpaque(Viewpoint viewpoint);

	/** Draws the other opaque layers. */
	abstract void drawDeferred(Viewpoint viewpoint);

	abstract void drawTranslucent(RenderType type, int layer, Viewpoint viewpoint);

	/**
	 * Draws what {@link #findInView} found for one layer.
	 * @param from and to which of the draws
	 */
	abstract void drawRuns(int layer, int from, int to);

	/** @return how far away everything is in front of the fog, 0 if there is something that has to look at the fog in any case */
	final float fogFreeDistance() {
		boolean isSolid = !isAnySheer && RenderSystem.getShaderColor()[3] == 1;
		return isSolid ? Math.max(0, RenderSystem.getShaderFogStart() - FOG_MARGIN) : 0;
	}

	/**
	 * Finds all sections in view, hidden or not. See docs/PROOF.md, lemma 14.
	 * @return how many draws that may take at most, see {@link #writeDraws}
	 */
	final int findInView(Vec3 camera) {
		int[] near = isNear ? nearTranslucent : translucent;
		var narrowed = isNear && !FramePacing.isCardWaiting() && viewReachPause.isOver() && narrow(camera) ? viewReach : null;
		countedFogFreeDistance = fogFreeDistance();
		opaqueInView.allow(Mood.now());
		opaqueInView.find(opaque, isNear ? nearCount : opaque.length, frustum.planes, camera, frustum.eye, narrowed,
				countedFogFreeDistance);
		translucentInView.find(near, near.length, frustum.planes, camera, frustum.eye, narrowed, 0);
		int most = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			most += inView(layer).mostDraws(layer);
		}
		return Math.max(1, most);
	}

	/** @return whether {@link #viewReach} knows what can be seen in this view */
	private boolean narrow(Vec3 camera) {
		long start = System.nanoTime();
		boolean isKnown = viewReach.look(reach, frustum.planes, camera, frustum.eye);
		viewReachPause.took(System.nanoTime() - start);
		return isKnown;
	}

	private SectionsInView inView(int layer) {
		return layer < Layer.OPAQUE ? opaqueInView : translucentInView;
	}

	/**
	 * Writes the draws of a layer for what was found last.
	 * @param to and firstVertices as in {@link SectionsInView#write(int, long, long)}
	 */
	final void writeDraws(int layer, long to, long firstVertices) {
		drawCounts[layer] = inView(layer).write(layer, to, firstVertices);
		fogFreeCounts[layer] = inView(layer).fogFreeDraws;
	}

	final void drawInView(int from, int to, Viewpoint viewpoint) {
		for (int layer = from; layer < to; layer++) {
			if (drawCounts[layer] == 0) {
				continue;
			}
			Layer.type(layer).setupRenderState();
			// The fog may have come closer since they were counted
			int fogFree = countedFogFreeDistance <= fogFreeDistance() ? fogFreeCounts[layer] : 0;
			drawInView(fogFreePrograms[layer], layer, 0, fogFree, viewpoint);
			drawInView(programs[layer], layer, fogFree, drawCounts[layer], viewpoint);
			Layer.type(layer).clearRenderState();
		}
	}

	private void drawInView(Program program, int layer, int from, int to, Viewpoint viewpoint) {
		if (from < to) {
			prepare(program, layer, viewpoint);
			bindVertexArray(vertexArray);
			drawRuns(layer, from, to);
		}
	}

	/** Everything a translucent layer needs but the draws. */
	final void prepareTranslucent(int layer, Viewpoint viewpoint) {
		var hulls = layer == Layer.TRANSLUCENT ? ShipHulls.now() : null;
		if (hulls == null) {
			prepare(programs[layer], layer, viewpoint);
		} else {
			var program = TerrainPrograms.create(pages, Mood.of(layer, mood), "WATER", "HULLS");
			prepare(program, layer, viewpoint);
			program.set("HullBegin", HULL_BEGIN_UNIT);
			program.set("HullEnd", HULL_END_UNIT);
			BufferTexture.show(HULL_BEGIN_UNIT, GL11C.GL_TEXTURE_2D, hulls.begin());
			BufferTexture.show(HULL_END_UNIT, GL11C.GL_TEXTURE_2D, hulls.end());
		}
		bindVertexArray(vertexArray);
	}

	/** Uses a program and tells it all that Minecraft's own shaders know. */
	void prepare(Program program, int layer, Viewpoint viewpoint) {
		program.use();
		program.set("ViewProjection", viewpoint.viewProjection(product));
		var depth = CameraPrecision.depthOf(viewpoint.projection());
		program.set("DepthOf", depth[0], depth[1]);
		viewpoint.setCamera(program, "CameraBlock", "CameraOffset");
		program.set("Eye", frustum.eye.x, frustum.eye.y, frustum.eye.z);
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("ColorModulator", RenderSystem.getShaderColor());
		corners.bind(program, 0, "Corners");
		Mood.now().tell(program, Mood.of(layer, mood));
		program.set("Sampler0", 0);
		program.set("Sampler2", 2);
		bindMinecraftsTexture(2);
		bindMinecraftsTexture(0);
	}

	static void bindMinecraftsTexture(int unit) {
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + unit);
		RenderSystem.bindTexture(RenderSystem.getShaderTexture(unit));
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

	final int quads() {
		return arena.used();
	}

	final long bytes() {
		return buffers().mapToLong(Buffer::size).sum();
	}

	/** @return all buffers that belong to the terrain */
	Stream<Buffer> buffers() {
		return Stream.of(corners.buffer, origins, indices);
	}

	void delete() {
		rememberDensity((float) arena.used() / slots);
		buffers().forEach(Buffer::recycle);
		corners.delete();
		GL30C.glDeleteVertexArrays(vertexArray);
	}

	private static void rememberDensity(float quadsPerSlot) {
		lastDensity = quadsPerSlot;
	}
}
