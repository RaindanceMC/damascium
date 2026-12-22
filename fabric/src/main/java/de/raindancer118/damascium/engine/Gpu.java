package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.batch.Ring;
import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.ARBIndirectParameters;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Everything that lives on the graphics card: the geometry of all sections, and the shaders that choose and draw it.
 *
 * <p>In a forest nine out of ten quads that face the camera are hidden by others. So each frame first draws exactly the
 * quads that were visible in the last one, then tests every other quad against their depth and draws what turned out to be
 * visible, too. Nothing is ever missing, and hardly anything is drawn in vain. While neither the view nor the world changes,
 * the same draws give the same picture and all of the testing is skipped. Where so little is hidden that the testing costs more
 * than it saves, frames go without it.
 */
final class Gpu {
	private static final int SECTION_BYTES = 80;
	private static final int COMMAND_BYTES = 20;
	private static final int BOX_BYTES = 8;
	/** Two gigabytes of them. More only means that growing gets expensive. */
	private static final long MOST_QUADS = 1 << 25;
	/** Where a block of quads is, as four numbers. */
	private static final int BLOCK_BYTES = 16;
	/** Sides facing the camera fall into at most this many separate runs per layer. */
	private static final int RUNS = 4;
	/** Quads per draw. The shared index buffer is that long. */
	private static final int CHUNK = 1 << 16;
	/** The dispatch, then the totals. See frame.glsl. */
	private static final int FRAME_HEAD_BYTES = 48;
	/** Beyond the texture units Minecraft keeps track of. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;
	private static final int LEVELS = 6;
	/** Two runs of the solid layer, then one per layer. See cull.csh */
	private static final int SHADOW_LISTS = 5;
	private static final String[] ALPHA_TEST = {"OPAQUE", "ALPHA_TEST 0.5", "ALPHA_TEST 0.1"};
	/** Distant Horizons blends what is there before the last opaque layer into its own picture, so with it that layer waits for its turn. */
	private static final int AT_ONCE = Platform.isLoaded("distanthorizons") ? Layer.CUTOUT : Layer.OPAQUE;
	private static Boolean supportsPacks;

	private static final int LEAST_QUADS = 1 << 20;
	/** Quads per slot in the last world. The next one starts with as much memory, growing step by step holds up the chunks. */
	private static float density;

	private final Arena arena;
	private final Buffer quads;
	private final Buffer boxes;
	private final Buffer blocks;
	private final Buffer sections;
	/** One {@link Mark} per quad, only for shader packs. */
	private final Buffer marks;
	private final Buffer shadowCommands = new Buffer(1 << 12);
	private final Buffer opaqueOrder = new Buffer(1 << 16);
	private final Buffer translucentOrder = new Buffer(1 << 14);
	private final Buffer work = new Buffer(1 << 16);
	/** What the last frame found visible, and what this one does. They take turns. */
	private Found last;
	private Found next;
	private final Buffer emptyFrame = new Buffer(1 << 12);
	private final Buffer blendedCommands = new Buffer(1 << 16);
	private Buffer indices;
	private int indexedQuads;
	private final int vertexArray = GL45C.glCreateVertexArrays();
	private final int listArray = GL45C.glCreateVertexArrays();
	private final Program cullOpaque;
	private final Program cullBlended;
	private final Program pick;
	private final Program shrink = Program.compute("pyramid");
	private final Program shrinkFurther = Program.compute("pyramid", "CONTINUED");
	private final Program[] opaque = new Program[Layer.OPAQUE];
	/** For the list of the last frame if some of its quads are gone since. */
	private final Program[] changedOpaque = new Program[Layer.OPAQUE];
	/** Whole runs of quads, one program per layer. */
	private final Program[] plain = new Program[Layer.COUNT];
	/** null as long as there is no shader pack. Those bring their own programs in place of the last ones. */
	private final PackPainter pack;
	private PackPainter.Step step = PackPainter.Step.BOTH;
	private final Program cullShadow;
	/** The card can read how many draws there are, so those with nothing to draw do not even get into the list. */
	private final boolean counted;
	private final Buffer shadowLengths = new Buffer(4 * SHADOW_LISTS);
	/** For frames without any test. null with shader packs, like all that follows. */
	private final InView inView;
	private final InView.Sight opaqueInView;
	private final InView.Sight blendedInView;
	private final Ring draws;
	private final long[] drawsOf = new long[Layer.COUNT];
	private final int[] drawCounts = new int[Layer.COUNT];
	private final Trial trial = new Trial();
	private final Stopwatch stopwatch;
	private int pyramid;
	private int pyramidWidth;
	private int pyramidHeight;
	int opaqueCount;
	private int translucentCount;
	private final int[] layerQuads = new int[Layer.OPAQUE];
	private final int[] listStarts = new int[Layer.OPAQUE];
	private int listLength;
	private int opaqueSections;
	private int chunks;
	private int workRegion;
	private boolean resized = true;
	/** Something came or went since the last frame, so its list may be incomplete. */
	private boolean changed = true;
	/** Whether the last list holds all that is visible in the last view, and how this frame uses it: draws just that or does without. */
	private boolean tested;
	private boolean repeated;
	private boolean direct;
	private int[] listed = {};
	private Reach.Result reach;
	/** The first ones of the list are enough while the eye stays in its section. */
	private int nearCount;
	private int[] nearBlended = {};
	private boolean near;
	private Vector3f eye = new Vector3f();
	private int[] listedBlended = {};
	/** The last search that reached each slot. */
	private final int[] reachOf;
	private int reaches;
	/** Its list may even contain quads that are gone. */
	private boolean removed;
	/** Something waits for {@link #drawLeftovers}, and whether quads of it were gone. */
	private boolean leftovers;
	private final Matrix4f lastMatrix = new Matrix4f();
	private Vec3 lastCamera = Vec3.ZERO;
	private int lastWidth;
	private int lastHeight;
	private final Vector4f[] planes = new Vector4f[6];
	private final Matrix4f matrix = new Matrix4f();
	private boolean sameView;
	private float[] magnitude;
	private Matrix4f projection;
	private float[] depthOf;
	private final float snap = 1F / (1 << GL11C.glGetInteger(GL11C.GL_SUBPIXEL_BITS));

	private final class Found {
		/** One bit per quad. */
		final Buffer visible = new Buffer((long) arena.capacity() / Quads.BLOCK * 4);
		final Buffer list = new Buffer(1 << 20);
		final Buffer frame = new Buffer(1 << 12);
		int chunks;

		Found() {
			visible.clear();
		}
	}

	Gpu(int slots, TerrainPasses passes) {
		arena = new Arena(whole((int) Math.clamp((long) (density * slots), LEAST_QUADS, MOST_QUADS)));
		quads = Buffer.large((long) arena.capacity() * Quads.BYTES, MOST_QUADS * Quads.BYTES);
		boxes = Buffer.large((long) arena.capacity() * BOX_BYTES, MOST_QUADS * BOX_BYTES);
		blocks = new Buffer((long) arena.capacity() / Quads.BLOCK * BLOCK_BYTES);
		last = new Found();
		next = new Found();
		pack = passes == null ? null : new PackPainter(passes);
		marks = pack == null ? null : Buffer.large(4L * arena.capacity(), 4 * MOST_QUADS);
		String[] loose = pack == null ? new String[0] : new String[]{"LOOSE"};
		cullOpaque = Program.compute("cull", with("OPAQUE", loose));
		cullBlended = Program.compute("cull", with("BLENDED", loose));
		// Minecraft asks for OpenGL 3.2 and gets exactly that number, whatever the driver can do
		counted = GL.getCapabilities().GL_ARB_indirect_parameters;
		cullShadow = pack == null ? null : Program.compute("cull", "SHADOW", counted ? "COUNTED" : "UNCOUNTED");
		pick = Program.compute("pick", loose);
		for (int layer = 0; layer < Layer.OPAQUE && pack == null; layer++) {
			String pairs = layer == Layer.SOLID ? "SINGLE" : "FLOWERS";
			opaque[layer] = Program.draw("terrain", "LISTED", pairs, ALPHA_TEST[layer]);
			changedOpaque[layer] = Program.draw("terrain", "LISTED", "CHANGED", pairs, ALPHA_TEST[layer]);
			plain[layer] = Program.draw("terrain", pairs, ALPHA_TEST[layer]);
		}
		plain[Layer.TRANSLUCENT] = pack == null ? Program.draw("terrain", "WATER") : null;
		plain[Layer.TRIPWIRE] = plain[Layer.CUTOUT];
		inView = pack == null ? new InView(slots) : null;
		opaqueInView = pack == null ? inView.new Sight() : null;
		blendedInView = pack == null ? inView.new Sight() : null;
		draws = pack == null ? new Ring(1 << 18) : null;
		stopwatch = pack == null ? new Stopwatch(trial::took) : null;
		sections = new Buffer((long) slots * SECTION_BYTES);
		reachOf = new int[slots];
		for (int i = 0; i < planes.length; i++) {
			planes[i] = new Vector4f();
		}
		GL45C.glEnableVertexArrayAttrib(vertexArray, 0);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 0, 4, GL11C.GL_UNSIGNED_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 0, 0);
		GL45C.glEnableVertexArrayAttrib(vertexArray, 1);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 1, 3, GL11C.GL_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 1, 1);
		GL45C.glVertexArrayBindingDivisor(vertexArray, 1, 1);
		GL45C.glVertexArrayVertexBuffer(vertexArray, 1, sections.id(), 0, SECTION_BYTES);
		GL45C.glVertexArrayVertexBuffer(vertexArray, 0, quads.id(), 0, 4 * Quads.CORNER_INTS);
		index(CHUNK);
	}

	private static String[] with(String first, String... others) {
		var all = Arrays.copyOf(others, others.length + 1);
		all[others.length] = first;
		return all;
	}

	/** Packs read the terrain in the vertex shader and get the lower storage bindings for themselves. */
	static boolean supportsPacks() {
		// Asked every frame, and the driver would finish everything that is still queued before each answer
		if (supportsPacks == null) {
			supportsPacks = GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 6
				&& GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) > TerrainPasses.FIRST_STORAGE + 5;
		}
		return supportsPacks;
	}

	static boolean supported() {
		var can = GL.getCapabilities();
		return (can.OpenGL45 || can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage && can.GL_ARB_compute_shader && can.GL_ARB_shader_storage_buffer_object
			&& can.GL_ARB_multi_draw_indirect && can.GL_ARB_base_instance && can.GL_ARB_clear_buffer_object && can.GL_ARB_shader_image_load_store
			&& can.GL_ARB_vertex_attrib_binding && can.GL_ARB_texture_storage)
			&& GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 4 && GL11C.glGetInteger(GL43C.GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS) >= 7;
	}

	/** All quads share one index pattern, which has to be as long as the longest run. */
	private void index(int most) {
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
		GL45C.glVertexArrayElementBuffer(vertexArray, indices.id());
		GL45C.glVertexArrayElementBuffer(listArray, indices.id());
	}

	private static int whole(int quads) {
		return (quads + Quads.BLOCK - 1) / Quads.BLOCK * Quads.BLOCK;
	}

	void store(Section section, Mesh mesh) {
		int count = whole(mesh.total);
		int start = arena.take(count);
		if (start < 0) {
			// Without copying, small steps are cheap and waste less
			arena.grow(whole(arena.capacity() + Math.max(arena.capacity() / (quads.growsInPlace() ? 16 : 2), count)));
			long capacity = arena.capacity();
			quads.ensure(capacity * Quads.BYTES, true);
			boxes.ensure(capacity * BOX_BYTES, true);
			blocks.ensure(capacity / Quads.BLOCK * BLOCK_BYTES, true);
			if (marks != null) {
				marks.ensure(4 * capacity, true);
			}
			for (var found : new Found[]{last, next}) {
				long before = found.visible.size();
				if (found.visible.ensure(capacity / Quads.BLOCK * 4, true)) {
					found.visible.clear(before, found.visible.size() - before);
				}
			}
			GL45C.glVertexArrayVertexBuffer(vertexArray, 0, quads.id(), 0, 4 * Quads.CORNER_INTS);
			start = arena.take(count);
		}
		if (mesh.total > indexedQuads) {
			index(Math.max(mesh.total, 2 * indexedQuads));
		}
		section.base = start;
		quads.write((long) start * Quads.BYTES, mesh.quads);
		int opaqueQuads = mesh.opaque();
		if (opaqueQuads > 0) {
			boxes.write((long) start * BOX_BYTES, mesh.boxes);
		}
		if (marks != null) {
			marks.write(4L * start, mesh.marks);
		}
		// Packs read the translucent ones the same way
		int placed = pack == null ? opaqueQuads : mesh.total;
		if (placed > 0) {
			try (var stack = MemoryStack.stackPush()) {
				int used = whole(placed) / Quads.BLOCK;
				var place = used <= 256 ? stack.malloc(used * BLOCK_BYTES) : MemoryUtil.memAlloc(used * BLOCK_BYTES);
				for (int i = 0; i < used; i++) {
					place.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(0);
				}
				blocks.write((long) start / Quads.BLOCK * BLOCK_BYTES, place.flip());
				if (used > 256) {
					MemoryUtil.memFree(place);
				}
			}
		}
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			section.layers[group / Quads.SIDES] += mesh.counts[group];
		}
		account(section, 1);
	}

	/** Keeps track of how much the shaders could list at most. */
	private void account(Section section, int sign) {
		changed |= isInView(section);
		int all = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			layerQuads[layer] += sign * section.layers[layer];
			all += section.layers[layer];
		}
		if (all > 0) {
			opaqueSections += sign;
			resized = true;
		}
	}

	/** Takes the quads out of the list of the last frame. */
	private void forget(Section section) {
		if (section.opaque > 0) {
			last.visible.clear((long) section.base / Quads.BLOCK * 4, 4L * whole(section.opaque) / Quads.BLOCK);
			removed = true;
		}
	}

	void free(Section section) {
		forget(section);
		if (inView != null) {
			inView.forget(section.slot);
		}
		arena.give(section.base, whole(section.total));
		account(section, -1);
		Arrays.fill(section.layers, 0);
	}

	private void resize() {
		resized = false;
		listLength = 0;
		int most = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			listStarts[layer] = listLength;
			listLength += layerQuads[layer];
			most = Math.max(most, layerQuads[layer]);
		}
		// Every run of sides can start and end inside of a block
		workRegion = listLength / Quads.BLOCK + 2 * RUNS * Layer.OPAQUE * opaqueSections;
		work.ensure(8L * workRegion, false);
		chunks = most / CHUNK + 1;
		int[] data = new int[(FRAME_HEAD_BYTES + 2 * Layer.OPAQUE * chunks * COMMAND_BYTES) / 4];
		data[1] = 1;
		data[2] = 1;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int end = listStarts[layer] + layerQuads[layer];
			for (int chunk = 0; chunk < chunks; chunk++) {
				int known = (int) (drawOffset(layer, chunks) / 4) + chunk * COMMAND_BYTES / 4;
				data[known + 1] = 1;
				data[known + 3] = 4 * (listStarts[layer] + chunk * CHUNK);
				int fresh = known + chunks * COMMAND_BYTES / 4;
				data[fresh + 1] = 1;
				data[fresh + 2] = 6 * CHUNK;
				data[fresh + 3] = 4 * (end - (chunks - chunk) * CHUNK);
			}
		}
		emptyFrame.ensure(4L * data.length, false);
		emptyFrame.write(data);
	}

	/** Where the draws of a layer start: first those for quads that were drawn before, then as many for new ones. */
	private static long drawOffset(int layer, int chunks) {
		return FRAME_HEAD_BYTES + 2L * layer * chunks * COMMAND_BYTES;
	}

	void replace(int start, int[] data, int[] newMarks) {
		replace(quads, (long) start * Quads.BYTES, data);
		if (marks != null) {
			replace(marks, 4L * start, newMarks);
		}
	}

	private static void replace(Buffer buffer, long offset, int[] data) {
		var copy = MemoryUtil.memAlloc(4 * data.length);
		copy.asIntBuffer().put(data);
		buffer.write(offset, copy);
		MemoryUtil.memFree(copy);
	}

	void describe(Section section, Mesh mesh) {
		changed |= isInView(section);
		if (inView != null) {
			inView.describe(section.slot, section.x << 4, section.y << 4, section.z << 4, mesh.low, mesh.high, section.base, mesh.counts);
		}
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.calloc(SECTION_BYTES);
			data.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(mesh.low).putInt(mesh.high).putInt(section.base);
			for (int count : mesh.counts) {
				data.putShort((short) count);
			}
			data.putInt(SECTION_BYTES - 8, mesh.leaks);
			data.clear();
			sections.write((long) section.slot * SECTION_BYTES, data);
		}
	}

	/** Holes in textures moved, so other quads may be visible through them. */
	void texturesChanged() {
		changed = true;
	}

	void choose(Reach.Result reach, byte[] content, Section[] all) {
		this.reach = reach;
		int[] opaque = reach.opaque(content);
		int[] translucent = reach.translucent(content);
		changed = true;
		// What left the reach must not be drawn once more
		reaches++;
		for (int slot : opaque) {
			reachOf[slot] = reaches;
		}
		for (int slot : listed) {
			if (reachOf[slot] != reaches && all[slot].total > 0) {
				forget(all[slot]);
			}
		}
		listed = opaque;
		listedBlended = translucent;
		nearCount = reach.countNear(opaque);
		nearBlended = reach.near(translucent);
		opaqueCount = opaque.length;
		translucentCount = translucent.length;
		opaqueOrder.ensure(4L * opaqueCount, false);
		opaqueOrder.write(opaque);
		translucentOrder.ensure(4L * translucentCount, false);
		translucentOrder.write(translucent);
		blendedCommands.ensure(2L * translucentCount * COMMAND_BYTES, false);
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

	/** @return whether the section touches the last view, however far its faces reach out of it */
	boolean isInView(Section section) {
		float x = (float) ((section.x << 4) - lastCamera.x) - 8;
		float y = (float) ((section.y << 4) - lastCamera.y) - 8;
		float z = (float) ((section.z << 4) - lastCamera.z) - 8;
		return InView.isInView(planes, x, y, z, x + 32, y + 32, z + 32);
	}

	/** Draws all opaque terrain and works out which translucent sections are visible. */
	void drawOpaque(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (opaqueCount + translucentCount == 0) {
			return;
		}
		magnitude = Lens.magnitude(view, projection);
		this.projection = projection;
		depthOf = Lens.depthOf(projection);
		// What packs move changes from frame to frame
		boolean same = sameView && !changed && pack == null;
		repeated = same && tested;
		if (repeated) {
			drawKnown(last, false, 0, AT_ONCE, view, projection, camera);
			leftovers = true;
			release();
			return;
		}
		if (pack == null) {
			direct = !same && trial.second();
			if (!same) {
				startTrial();
			}
			if (direct) {
				tested = false;
				changed = false;
				leftovers = true;
				listInView(camera);
				drawInView(0, AT_ONCE, view, projection, camera);
				endTrial(AT_ONCE);
				release();
				return;
			}
		}
		tested = true;
		step = pack != null && pack.startOpaque() ? PackPainter.Step.DEPTH : PackPainter.Step.BOTH;
		drawKnown(last, removed, 0, AT_ONCE, view, projection, camera);
		leftovers = true;
		changed = false;
		removed = false;
		if (resized) {
			resize();
		}
		next.chunks = chunks;
		next.list.ensure(4L * listLength, false);
		long bytes = drawOffset(Layer.OPAQUE, chunks);
		next.frame.ensure(bytes, false);
		emptyFrame.copyTo(next.frame, bytes);
		next.visible.clear();
		buildPyramid();
		cullOpaque(matrix, camera);
		cullBlended(matrix, camera);
		pick(matrix, camera);
		drawNew(next, 0, AT_ONCE, view, projection, camera);
		if (step == PackPainter.Step.DEPTH) {
			step = PackPainter.Step.COLOR;
			drawKnown(next, false, 0, AT_ONCE, view, projection, camera);
		}
		if (pack != null) {
			pack.stopOpaque();
			pack.listen();
		}
		// Buffers are cleared, copied and grown between frames, after what the shaders wrote
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		endTrial(AT_ONCE);
		release();
		var found = next;
		next = last;
		last = found;
	}

	/** The last opaque layer, if it had to wait. By now it is known what of it can be seen. Packs get all layers at once. */
	void drawLeftovers(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!leftovers || AT_ONCE == Layer.OPAQUE || pack != null) {
			return;
		}
		leftovers = false;
		if (direct && !repeated) {
			drawInView(AT_ONCE, Layer.OPAQUE, view, projection, camera);
		} else {
			drawKnown(last, false, AT_ONCE, Layer.OPAQUE, view, projection, camera);
		}
		endTrial(Layer.OPAQUE);
		release();
	}

	private void startTrial() {
		if (trial.wantsTime()) {
			stopwatch.start(direct);
		}
	}

	/** @param drawn the layers so far. Only all of them together tell which way is faster. */
	private void endTrial(int drawn) {
		if (stopwatch != null && drawn == Layer.OPAQUE) {
			stopwatch.stop();
		}
	}

	/** Lemma 14: all quads in view, hidden or not. */
	private void listInView(Vec3 camera) {
		int[] blended = near ? nearBlended : listedBlended;
		opaqueInView.look(listed, near ? nearCount : listed.length, planes, camera, eye);
		blendedInView.look(blended, blended.length, planes, camera, eye);
		int most = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			most += sight(layer).most(layer);
		}
		int at = draws.take(Math.max(1, most) * COMMAND_BYTES, 4);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			drawsOf[layer] = at;
			drawCounts[layer] = sight(layer).write(layer, draws.address(at));
			at += drawCounts[layer] * COMMAND_BYTES;
		}
	}

	private InView.Sight sight(int layer) {
		return layer < Layer.OPAQUE ? opaqueInView : blendedInView;
	}

	private void drawInView(int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		for (int layer = from; layer < to; layer++) {
			if (drawCounts[layer] == 0) {
				continue;
			}
			types[layer].setupRenderState();
			prepare(plain[layer], view, projection, camera);
			quads.bindStorage(0);
			bindVertexArray(vertexArray);
			drawRuns(layer);
			types[layer].clearRenderState();
		}
	}

	private void drawRuns(int layer) {
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, draws.id());
		drawLayer(layer, drawsOf[layer], drawCounts[layer]);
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

	/** First step: which sections could be seen? */
	private void cullOpaque(Matrix4f matrix, Vec3 camera) {
		opaqueOrder.bindStorage(1);
		work.bindStorage(5);
		cull(cullOpaque, near ? nearCount : opaqueCount, workRegion, matrix, camera);
	}

	private void cullBlended(Matrix4f matrix, Vec3 camera) {
		translucentOrder.bindStorage(1);
		blendedCommands.bindStorage(3);
		cull(cullBlended, translucentCount, translucentCount, matrix, camera);
	}

	private void cull(Program program, int total, int region, Matrix4f matrix, Vec3 camera) {
		if (total == 0) {
			return;
		}
		sections.bindStorage(0);
		next.frame.bindStorage(4);
		program.use();
		program.set("Total", total);
		program.set("Region", region);
		program.set("Planes", planes);
		program.set("Eye", eye.x, eye.y, eye.z);
		look(program, matrix, camera);
		GL43C.glDispatchCompute((total + 63) / 64, 1, 1);
	}

	/** Second step: which quads of these? */
	private void pick(Matrix4f matrix, Vec3 camera) {
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		blocks.bindStorage(0);
		work.bindStorage(1);
		next.visible.bindStorage(2);
		next.list.bindStorage(3);
		next.frame.bindStorage(4);
		boxes.bindStorage(5);
		last.visible.bindStorage(6);
		pick.use();
		pick.set("Region", workRegion);
		pick.set("ListStarts", listStarts[0], listStarts[1], listStarts[2], listLength);
		pick.set("Chunks", chunks);
		look(pick, matrix, camera);
		next.frame.bind(GL43C.GL_DISPATCH_INDIRECT_BUFFER);
		GL43C.glDispatchComputeIndirect(0);
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
	}

	private void look(Program program, Matrix4f matrix, Vec3 camera) {
		place(program, camera);
		if (pack != null) {
			pack.loosen(program, this.projection);
		}
		program.set("ViewProjection", matrix);
		program.set("Magnitude", magnitude);
		program.set("DepthOf", depthOf[0], depthOf[1]);
		program.set("Snap", snap);
		program.set("ScreenSize", (float) screenWidth(), screenHeight());
		program.set("Pyramid", PYRAMID_UNIT);
		program.set("Levels", LEVELS);
	}

	/** Splits the camera position, so distant coordinates keep their precision. */
	private static void place(Program program, Vec3 camera) {
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set("CameraBlock", x, y, z);
		program.set("CameraOffset", (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
	}

	/** Everything an earlier frame found. */
	private void drawKnown(Found found, boolean removed, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (found.chunks > 0 || pack != null) {
			drawList(found, removed ? changedOpaque : opaque, 0, 2 * found.chunks, from, to, view, projection, camera);
		}
	}

	private void drawNew(Found found, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		drawList(found, opaque, found.chunks, found.chunks, from, to, view, projection, camera);
	}

	private void drawList(Found found, Program[] programs, int firstDraw, int draws, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (pack != null) {
			drawPacked(found, programs == changedOpaque, firstDraw, draws, view, projection, camera);
			return;
		}
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		for (int layer = from; layer < to; layer++) {
			types[layer].setupRenderState();
			prepare(programs[layer], view, projection, camera);
			quads.bindStorage(0);
			blocks.bindStorage(1);
			found.list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawLayer(layer, drawOffset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			types[layer].clearRenderState();
		}
	}

	private void drawPacked(Found found, boolean removed, int firstDraw, int draws, Matrix4f view, Matrix4f projection, Vec3 camera) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, view, projection, camera);
			if (program != null && draws > 0) {
				program.set("damascium_Changed", removed ? 1 : 0);
				bindPacked();
				found.list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				found.visible.bindStorage(TerrainPasses.FIRST_STORAGE + 4);
				found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
				drawLayer(layer, drawOffset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			}
			pack.end(layer);
		}
	}

	private void bindPacked() {
		quads.bindStorage(TerrainPasses.FIRST_STORAGE);
		blocks.bindStorage(TerrainPasses.FIRST_STORAGE + 1);
		marks.bindStorage(TerrainPasses.FIRST_STORAGE + 2);
		bindVertexArray(listArray);
	}

	/** One layer as the light of a shader pack sees it. The first one works out for all of them which sections matter. */
	void drawShadow(int layer, Matrix4f view, Matrix4f projection, Vec3 camera, Matrix4f picture) {
		if (layer == Layer.TRIPWIRE) {
			return;
		}
		if (layer == Layer.SOLID) {
			cullShadow(camera, picture);
		}
		int count = layer == Layer.TRANSLUCENT ? translucentCount : opaqueCount;
		var program = count == 0 ? null : pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
		if (program != null) {
			bindPacked();
			shadowCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			for (int list = layer == Layer.SOLID ? 0 : layer + 1; list <= layer + 1; list++) {
				long offset = (long) list * opaqueCount * COMMAND_BYTES;
				if (counted) {
					shadowLengths.bind(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB);
					ARBIndirectParameters.glMultiDrawElementsIndirectCountARB(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, 4L * list, count, COMMAND_BYTES);
				} else {
					GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, count, COMMAND_BYTES);
				}
			}
		}
		if (count > 0) {
			pack.end(layer);
		}
		release();
	}

	private void cullShadow(Vec3 camera, Matrix4f picture) {
		var passes = pack.passes;
		var volume = passes.everyShadow() ? new Vector4f[0] : ShadowVolume.planes(picture, passes.lightDirection());
		shadowCommands.ensure(((SHADOW_LISTS - 1L) * opaqueCount + translucentCount) * COMMAND_BYTES, false);
		shadowLengths.clear();
		sections.bindStorage(0);
		shadowLengths.bindStorage(2);
		cullShadow.use();
		place(cullShadow, camera);
		cullShadow.set("PlaneCount", volume.length);
		cullShadow.set("Planes", volume);
		cullShadow.set("Reach", passes.shadowReach() < 0 ? 1E9F : passes.shadowReach());
		cullShadow.set("Spare", pack.loose);
		cullShadow.set("Lit", passes.everyShadow() ? -1 : ShadowVolume.sides(passes.lightDirection()));
		for (int water = 0; water < 2; water++) {
			int count = water == 0 ? opaqueCount : translucentCount;
			if (count > 0) {
				(water == 0 ? opaqueOrder : translucentOrder).bindStorage(1);
				shadowCommands.bindStorage(3);
				cullShadow.set("Total", count);
				cullShadow.set("Region", opaqueCount);
				cullShadow.set("Water", water);
				GL43C.glDispatchCompute((count + 63) / 64, 1, 1);
			}
		}
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT);
	}

	private void drawLayer(int layer, long offset, int draws) {
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, draws, COMMAND_BYTES);
	}

	void drawBlended(RenderType type, int layer, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (translucentCount == 0) {
			return;
		}
		if (pack != null) {
			if (pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera) != null) {
				bindPacked();
				drawBlended(layer);
			}
			pack.end(layer);
			release();
			return;
		}
		if (direct && drawCounts[layer] == 0) {
			return;
		}
		type.setupRenderState();
		prepare(plain[layer], view, projection, camera);
		quads.bindStorage(0);
		bindVertexArray(vertexArray);
		if (direct) {
			drawRuns(layer);
		} else {
			drawBlended(layer);
		}
		release();
		type.clearRenderState();
	}

	private void drawBlended(int layer) {
		blendedCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
		long offset = (long) (layer - Layer.TRANSLUCENT) * translucentCount * COMMAND_BYTES;
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, translucentCount, COMMAND_BYTES);
	}

	private void prepare(Program program, Matrix4f view, Matrix4f projection, Vec3 camera) {
		program.use();
		program.set("ModelViewMat", view);
		program.set("ProjMat", projection);
		var depth = Lens.depthOf(projection);
		program.set("DepthOf", depth[0], depth[1]);
		place(program, camera);
		program.set("Eye", eye.x, eye.y, eye.z);
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("ColorModulator", RenderSystem.getShaderColor());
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

	private int screenWidth() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().width : pack.passes.width();
	}

	private int screenHeight() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().height : pack.passes.height();
	}

	/** Six levels in two steps, three each. A texel of the first covers 8x8 pixels. */
	private void buildPyramid() {
		int fromWidth = screenWidth();
		int fromHeight = screenHeight();
		int width = (fromWidth + 7) / 8;
		int height = (fromHeight + 7) / 8;
		if (width != pyramidWidth || height != pyramidHeight) {
			GL11C.glDeleteTextures(pyramid);
			pyramidWidth = width;
			pyramidHeight = height;
			// Powers of two halve evenly, so every texel covers exactly four of the level below
			int size = Math.max(1 << LEVELS - 1, Integer.highestOneBit(Math.max(width, height) * 2 - 1));
			pyramid = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(pyramid, LEVELS, GL30C.GL_R32F, size, size);
			GL45C.glTextureParameteri(pyramid, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_NEAREST);
			GL45C.glTextureParameteri(pyramid, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
			for (int level = 0; level < LEVELS; level++) {
				GL44C.glClearTexImage(pyramid, level, GL11C.GL_RED, GL11C.GL_FLOAT, (ByteBuffer) null);
			}
		}
		GL45C.glBindTextureUnit(DEPTH_UNIT, pack == null ? Minecraft.getInstance().getMainRenderTarget().getDepthTextureId() : pack.passes.depthTexture());
		GL45C.glBindTextureUnit(PYRAMID_UNIT, pyramid);
		reduce(shrink, DEPTH_UNIT, 0, fromWidth, fromHeight, width, height);
		reduce(shrinkFurther, PYRAMID_UNIT, 2, width + 3 >> 2, height + 3 >> 2, width + 7 >> 3, height + 7 >> 3);
	}

	private void reduce(Program program, int source, int level, int fromWidth, int fromHeight, int toWidth, int toHeight) {
		program.use();
		program.set("Source", source);
		program.set("Level", level);
		program.set("SourceSize", fromWidth, fromHeight);
		int first = source == DEPTH_UNIT ? 0 : level + 1;
		for (int i = 0; i < 3; i++) {
			GL42C.glBindImageTexture(i, pyramid, first + i, false, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R32F);
		}
		GL43C.glDispatchCompute((toWidth + 3) / 4, (toHeight + 3) / 4, 1);
		GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_FETCH_BARRIER_BIT);
	}

	int quads() {
		return arena.used();
	}

	long bytes() {
		return buffers().mapToLong(Buffer::size).sum();
	}

	private Stream<Buffer> buffers() {
		return Stream.of(quads, boxes, blocks, sections, marks, shadowCommands, shadowLengths, opaqueOrder, translucentOrder, work, emptyFrame, blendedCommands, indices, last.visible, last.list, last.frame,
			next.visible, next.list, next.frame).filter(Objects::nonNull);
	}

	void delete() {
		density = (float) arena.used() / reachOf.length;
		buffers().forEach(Buffer::delete);
		if (stopwatch != null) {
			stopwatch.delete();
			draws.delete();
		}
		if (pack != null) {
			pack.delete();
		}
		GL30C.glDeleteVertexArrays(vertexArray);
		GL30C.glDeleteVertexArrays(listArray);
		GL11C.glDeleteTextures(pyramid);
	}
}
