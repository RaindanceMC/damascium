package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.ARBIndirectParameters;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryStack;

/**
 * Everything that lives on the graphics card: the geometry of all sections, and the shaders that choose and draw it.
 *
 * <p>In a forest nine out of ten quads that face the camera are hidden by others. So each frame first draws exactly the
 * quads that were visible in the last one, then tests every other quad against their depth and draws what turned out to be
 * visible, too. Nothing is ever missing, and hardly anything is drawn in vain. While neither the view nor the world changes,
 * the same draws give the same picture and all of the testing is skipped. Where so little is hidden that the testing costs more
 * than it saves, frames go without it.
 */
final class ComputeRenderer extends TerrainRenderer {
	private static final int SECTION_BYTES = 80;
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	private static final int BOX_BYTES = 8;
	/** Beyond the texture units Minecraft keeps track of, and those in {@link TerrainRenderer}. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;
	private static final int LEVELS = 6;
	/** Two runs of the solid layer, then one per layer. See cull.csh */
	private static final int SHADOW_LISTS = 5;
	/** How many blocks faces can reach out of their section at most, see the bounds in cull.csh */
	private static final int LEANING = 8;
	private static Boolean supportsPacks;

	private final Buffer boxes;
	private final Buffer sections;
	/** One {@link Mark} per quad, only for shader packs. */
	private final Buffer marks;
	private final Buffer shadowCommands = new Buffer(1 << 12);
	private final Buffer opaqueOrder = new Buffer(1 << 16);
	private final Buffer translucentOrder = new Buffer(1 << 14);
	private final Buffer work = new Buffer(1 << 16);
	/** The visible quads of the last tested frame, until this one writes its own. */
	private final Buffer list;
	/** What the last frame found visible, and what this one does. They take turns. */
	private Found last;
	private Found next;
	private final Buffer emptyFrame = new Buffer(1 << 12);
	private final Buffer blendedCommands = new Buffer(1 << 16);
	private final int listArray = GL45C.glCreateVertexArrays();
	private final Program cullOpaque;
	private final Program cullBlended;
	private final Program pick;
	private final Program tally = Program.compute("tally");
	private final Program shrink = Program.compute("pyramid");
	private final Program shrinkFurther = Program.compute("pyramid", "CONTINUED");
	private final Program[] opaque;
	/** For the list of the last frame if some of its quads are gone since. */
	private final Program[] changedOpaque;
	/** The same two for frames in which everything is in front of the fog. */
	private final Program[] clearOpaque;
	private final Program[] clearChangedOpaque;
	/** null as long as there is no shader pack. Those bring their own programs in place of the last ones. */
	private final PackPainter pack;
	private PackPainter.Step step = PackPainter.Step.BOTH;
	/** Whether {@link #drawEarly} has chosen the step of this picture already */
	private boolean isChosen;
	private final Program cullShadow;
	private final Buffer shadowOrder = new Buffer(1 << 12);
	private final ShadowCasters casters = new ShadowCasters();
	private final ShadowCasters blendedCasters = new ShadowCasters();
	private boolean blendsShadow;
	private int shadowCount;
	/** The card can read how many draws there are, so those with nothing to draw do not even get into the list. */
	private final boolean counted;
	private final Buffer shadowLengths = new Buffer(QuadLists.COUNTER_BYTES * SHADOW_LISTS);
	/** For frames without any test. null with shader packs. */
	private final RingBuffer draws;
	private final long[] drawsOf = new long[Layer.COUNT];
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch;
	private int pyramid;
	private int pyramidWidth;
	private int pyramidHeight;
	private final QuadLists listing = new QuadLists();
	/** Whether the last list holds all that is visible in the last view, and how this frame uses it: draws just that or does without. */
	private boolean tested;
	private boolean repeated;
	private boolean direct;
	/** By home the last list that had it. */
	private int[] listOf = {};
	private int lists;
	/** Around everything opaque that may be drawn. */
	private final Extent extent = new Extent();
	/** Its list may even contain quads that are gone. */
	private boolean removed;
	/** Something waits for {@link #drawLeftovers}, and whether quads of it were gone. */
	private boolean leftovers;
	private float[] magnitude;
	private Matrix4f projection;
	private float[] depthOf;
	private final float snap = 1F / (1 << GL11C.glGetInteger(GL11C.GL_SUBPIXEL_BITS));

	private final class Found {
		/** One bit per quad. */
		final Buffer visible = new Buffer((long) arena.capacity() / Quads.BLOCK * 4);
		final Buffer frame = new Buffer(1 << 12);
		int chunks;

		Found() {
			visible.clear();
		}
	}

	ComputeRenderer(Grid grid, TerrainPasses passes) {
		super(grid, Buffer.limit() / BOX_BYTES, GL45C.glCreateVertexArrays(), passes == null);
		boxes = Buffer.large((long) arena.capacity() * BOX_BYTES, (long) most * BOX_BYTES);
		list = Buffer.large(1 << 16, 4L * most);
		last = new Found();
		next = new Found();
		pack = passes == null ? null : new PackPainter(passes);
		marks = pack == null ? null : Buffer.large(4L * arena.capacity(), 4L * most);
		String[] loose = pack == null ? new String[0] : new String[] {"LOOSE"};
		cullOpaque = Program.compute("cull", with("OPAQUE", loose));
		cullBlended = Program.compute("cull", with("BLENDED", loose));
		// Minecraft asks for OpenGL 3.2 and gets exactly that number, whatever the driver can do
		counted = GL.getCapabilities().GL_ARB_indirect_parameters;
		cullShadow = pack == null ? null : Program.compute("cull", "SHADOW", counted ? "COUNTED" : "UNCOUNTED");
		pick = Program.compute("pick", loose);
		opaque = pack == null ? opaque(pages, "LISTED") : null;
		changedOpaque = pack == null ? opaque(pages, "LISTED", "CHANGED") : null;
		clearOpaque = pack == null ? opaque(pages, "LISTED", "CLEAR") : null;
		clearChangedOpaque = pack == null ? opaque(pages, "LISTED", "CHANGED", "CLEAR") : null;
		draws = pack == null ? new RingBuffer(1 << 18) : null;
		stopwatch = pack == null ? new GpuStopwatch(trial::took) : null;
		sections = new Buffer(1 << 16);
		GL45C.glEnableVertexArrayAttrib(vertexArray, 0);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 0, 4, GL11C.GL_UNSIGNED_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 0, 0);
		GL45C.glEnableVertexArrayAttrib(vertexArray, 1);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 1, 3, GL11C.GL_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 1, 1);
		GL45C.glVertexArrayBindingDivisor(vertexArray, 1, 1);
		index(QuadLists.CHUNK);
	}

	@Override
	void connect() {
		GL45C.glVertexArrayVertexBuffer(vertexArray, 0, corners.buffer.id(), 0, 4 * Quads.CORNER_INTS);
		GL45C.glVertexArrayVertexBuffer(vertexArray, 1, sections.id(), 0, SECTION_BYTES);
		GL45C.glVertexArrayElementBuffer(vertexArray, indices.id());
		GL45C.glVertexArrayElementBuffer(listArray, indices.id());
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
			supportsPacks = !GpuFeatures.OLD && GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 6
					&& GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) > TerrainPasses.FIRST_STORAGE + 5;
		}
		return supportsPacks;
	}

	@Override
	void grow(long capacity) {
		super.grow(capacity);
		boxes.ensure(capacity * BOX_BYTES, true);
		if (marks != null) {
			marks.ensure(4 * capacity, true);
		}
		for (var found : new Found[] {last, next}) {
			long before = found.visible.size();
			if (found.visible.ensure(capacity / Quads.BLOCK * 4, true)) {
				found.visible.clear(before, found.visible.size() - before);
			}
		}
	}

	@Override
	void shrink(long capacity) {
		super.shrink(capacity);
		boxes.shrink(capacity * BOX_BYTES);
		if (marks != null) {
			marks.shrink(4 * capacity);
		}
	}

	@Override
	boolean store(Section section, Mesh mesh) {
		if (!super.store(section, mesh)) {
			return false;
		}
		int opaqueQuads = mesh.opaque();
		if (opaqueQuads > 0) {
			boxes.write((long) section.base * BOX_BYTES, mesh.boxes);
		}
		if (marks != null) {
			marks.write(4L * section.base, mesh.marks);
		}
		// Packs read the translucent ones the same way
		place(section, pack == null ? opaqueQuads : mesh.total);
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			section.layers[group / Quads.SIDES] += mesh.counts[group];
		}
		listing.account(section.layers, 1);
		return true;
	}

	/** Takes the quads out of the list of the last frame. */
	private void forget(Section section) {
		if (section.opaque > 0) {
			last.visible.clear((long) section.base / Quads.BLOCK * 4, 4L * Quads.whole(section.opaque) / Quads.BLOCK);
			removed = true;
		}
	}

	@Override
	void free(Section section) {
		forget(section);
		super.free(section);
		listing.account(section.layers, -1);
		Arrays.fill(section.layers, 0);
	}

	@Override
	void replace(int start, int[] data, int[] newMarks) {
		super.replace(start, data, newMarks);
		if (marks != null) {
			replace(marks, 4L * start, newMarks);
		}
	}

	@Override
	void describe(Section section, Mesh mesh) {
		super.describe(section, mesh);
		long offset = (long) section.home * SECTION_BYTES;
		if (sections.ensure(offset + SECTION_BYTES, true)) {
			connect();
		}
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.calloc(SECTION_BYTES);
			data.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(mesh.low).putInt(mesh.high)
					.putInt(section.base);
			for (int count : mesh.counts) {
				data.putShort((short) count);
			}
			data.putInt(SECTION_BYTES - 8, mesh.leaks);
			data.putInt(SECTION_BYTES - 4, mesh.up);
			data.clear();
			sections.write(offset, data);
		}
	}

	@Override
	void vacate(int home) {
		sections.clear((long) home * SECTION_BYTES, SECTION_BYTES);
	}

	@Override
	void choose(Reach.Result reach, byte[] content, Section[] all) {
		int[] before = listed;
		super.choose(reach, content, all);
		// What left the reach must not be drawn once more
		lists++;
		if (listOf.length < homes.most()) {
			listOf = Arrays.copyOf(listOf, homes.most() + homes.most() / 2);
		}
		extent.clear();
		for (int home : listed) {
			listOf[home] = lists;
			var section = homes.at(home);
			if (section != null) {
				extent.add(section.x << 4, section.y << 4, section.z << 4);
			}
		}
		for (int home : before) {
			var section = homes.at(home);
			if (listOf[home] != lists && section != null) {
				forget(section);
			}
		}
		opaqueOrder.ensure(4L * opaqueCount, false);
		opaqueOrder.write(listed);
		translucentOrder.ensure(4L * translucentCount, false);
		translucentOrder.write(listedBlended);
		blendedCommands.ensure(2L * translucentCount * COMMAND_BYTES, false);
	}

	/** Draws all opaque terrain and works out which translucent sections are visible. */
	@Override
	void drawOpaque(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (opaqueCount + translucentCount == 0) {
			return;
		}
		if (pack != null) {
			drawWithPack(view, projection, camera);
			return;
		}
		// The pyramid and what the last tested frame found belong to Minecraft's main target
		boolean isMain = DrawTarget.isMain();
		boolean same = sameView && !changed && isMain;
		repeated = same && tested;
		if (repeated) {
			drawKnown(last, false, 0, AT_ONCE, view, projection, camera);
			leftovers = true;
			release();
			return;
		}
		trial.look(view);
		direct = !isMain || !same && trial.second();
		if (!same && isMain) {
			startTrial();
		}
		leftovers = true;
		if (direct) {
			tested = false;
			changed = false;
			listInView(camera);
			drawInView(0, AT_ONCE, view, projection, camera);
		} else {
			tested = true;
			find(view, projection, camera);
			keep();
		}
		endTrial(AT_ONCE);
		release();
	}

	/** What packs move changes from picture to picture, so every one is tested. */
	private void drawWithPack(Matrix4f view, Matrix4f projection, Vec3 camera) {
		boolean isThere = isChosen && step == PackPainter.Step.DEPTH;
		if (!isChosen) {
			step = pack.startOpaque(view) ? PackPainter.Step.DEPTH : PackPainter.Step.BOTH;
		}
		isChosen = false;
		if (!isThere) {
			find(view, projection, camera);
		}
		if (step == PackPainter.Step.DEPTH) {
			step = PackPainter.Step.COLOR;
			drawKnown(next, false, 0, AT_ONCE, view, projection, camera);
		}
		pack.stopOpaque();
		pack.listen();
		keep();
		release();
	}

	/** @return whether the depth of all opaque terrain is there now, {@link #drawOpaque} only adds the colors then */
	boolean drawEarly(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (opaqueCount + translucentCount == 0) {
			return false;
		}
		isChosen = true;
		if (!pack.startOpaque(view)) {
			step = PackPainter.Step.BOTH;
			return false;
		}
		step = PackPainter.Step.DEPTH;
		find(view, projection, camera);
		release();
		return true;
	}

	/** The picture turned out to be another one. */
	void forgetEarly() {
		if (isChosen && step == PackPainter.Step.DEPTH) {
			GL44C.glClearTexImage(pack.passes.depthTexture(), 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, new float[] {1});
		}
		// Between the two some of what was found may have gone
		removed = true;
		isChosen = false;
	}

	/** Draws what the last picture found, then finds out what else can be seen and draws that. */
	private void find(Matrix4f view, Matrix4f projection, Vec3 camera) {
		magnitude = CameraPrecision.magnitude(view, projection);
		this.projection = projection;
		depthOf = CameraPrecision.depthOf(projection);
		drawKnown(last, removed, 0, AT_ONCE, view, projection, camera);
		changed = false;
		removed = false;
		int[] empty = listing.renew();
		if (empty != null) {
			work.ensure(8L * listing.blocks, false);
			emptyFrame.ensure(4L * empty.length, false);
			emptyFrame.write(empty);
		}
		next.chunks = listing.chunks;
		list.fit(4L * listing.length());
		long bytes = QuadLists.offset(Layer.OPAQUE, listing.chunks);
		next.frame.ensure(bytes, false);
		emptyFrame.copyTo(next.frame, bytes);
		next.visible.clear();
		buildPyramid();
		cullOpaque(matrix, camera);
		cullBlended(matrix, camera);
		pick(matrix, camera);
		drawNew(next, 0, AT_ONCE, view, projection, camera);
	}

	/** The next picture starts with what this one found. */
	private void keep() {
		// Buffers are cleared, copied and grown between frames, after what the shaders wrote
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		var found = next;
		next = last;
		last = found;
	}

	/** By now it is known what of it can be seen. Packs get all layers at once. */
	@Override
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

	private void listInView(Vec3 camera) {
		int at = draws.take(lookAround(camera) * COMMAND_BYTES, 4);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			drawsOf[layer] = at;
			write(layer, draws.address(at), 0);
			at += drawCounts[layer] * COMMAND_BYTES;
		}
	}

	@Override
	void drawRuns(int layer, int from, int to) {
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, draws.id());
		drawLayer(layer, drawsOf[layer] + (long) from * COMMAND_BYTES, to - from);
	}

	/** First step: which sections could be seen? */
	private void cullOpaque(Matrix4f matrix, Vec3 camera) {
		opaqueOrder.bindStorage(1);
		work.bindStorage(5);
		cull(cullOpaque, near ? nearCount : opaqueCount, listing.blocks, matrix, camera);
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
		list.bindStorage(3);
		next.frame.bindStorage(4);
		boxes.bindStorage(5);
		last.visible.bindStorage(6);
		pick.use();
		pick.set("Region", listing.blocks);
		pick.set("ListStarts", listing.starts[0], listing.starts[1], listing.starts[2], listing.starts[3]);
		look(pick, matrix, camera);
		next.frame.bind(GL43C.GL_DISPATCH_INDIRECT_BUFFER);
		GL43C.glDispatchComputeIndirect(0);
		GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		tally.use();
		tally.set("Chunks", listing.chunks);
		GL43C.glDispatchCompute((6 * listing.chunks + 31) / 32, 1, 1);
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

	/** Everything an earlier frame found. */
	private void drawKnown(Found found, boolean removed, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (found.chunks > 0 || pack != null) {
			drawList(found, removed, 0, 2 * found.chunks, from, to, view, projection, camera);
		}
	}

	private void drawNew(Found found, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		drawList(found, false, found.chunks, found.chunks, from, to, view, projection, camera);
	}

	private void drawList(Found found, boolean removed, int firstDraw, int draws, int from, int to, Matrix4f view, Matrix4f projection,
			Vec3 camera) {
		if (pack != null) {
			drawPacked(found, removed, firstDraw, draws, view, projection, camera);
			return;
		}
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		boolean isClear = extent.farthest(camera) < clearTo();
		var programs = isClear ? removed ? clearChangedOpaque : clearOpaque : removed ? changedOpaque : opaque;
		for (int layer = from; layer < to; layer++) {
			types[layer].setupRenderState();
			prepare(programs[layer], view, projection, camera);
			blocks.bindStorage(1);
			list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawLayer(layer, QuadLists.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			types[layer].clearRenderState();
		}
	}

	private void drawPacked(Found found, boolean removed, int firstDraw, int draws, Matrix4f view, Matrix4f projection, Vec3 camera) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, view, projection, camera);
			if (program != null && draws > 0) {
				program.set("damascium_Changed", removed ? 1 : 0);
				bindPacked(program);
				list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				found.visible.bindStorage(TerrainPasses.FIRST_STORAGE + 4);
				found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
				drawLayer(layer, QuadLists.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			}
			pack.end(layer);
		}
	}

	private void bindPacked(Program program) {
		corners.bind(program, TerrainPasses.FIRST_STORAGE, "damascium_Corners");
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
		int count = layer != Layer.TRANSLUCENT ? shadowCount : blendsShadow ? translucentCount : 0;
		var program = count == 0 ? null : pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
		if (program != null) {
			bindPacked(program);
			shadowCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			for (int list = layer == Layer.SOLID ? 0 : layer + 1; list <= layer + 1; list++) {
				long offset = (long) list * shadowCount * COMMAND_BYTES;
				if (counted) {
					shadowLengths.bind(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB);
					ARBIndirectParameters.glMultiDrawElementsIndirectCountARB(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset,
							(long) QuadLists.COUNTER_BYTES * list, count, COMMAND_BYTES);
				} else {
					GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, count, COMMAND_BYTES);
				}
			}
			if (counted) {
				// As long as it is bound, Mesa also cuts off the lists of draws that do not ask for it
				GL15C.glBindBuffer(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB, 0);
			}
		}
		if (count > 0) {
			pack.end(layer);
		}
		release();
	}

	@Override
	Rays.Light light() {
		if (pack == null || pack.passes.everyShadow() || pack.passes.shadowReach() == 0) {
			return null;
		}
		return new Rays.Light(pack.passes.lightDirection(), shadowReach(), pack.shadowDepth());
	}

	private float shadowReach() {
		float reach = pack.passes.shadowReach();
		return reach < 0 ? 1E9F : reach;
	}

	private boolean isAnyIn(Vector4f[] volume, int[] found, Vec3 camera) {
		float more = LEANING + pack.loose;
		for (int entry : found) {
			var section = homes.at(ShadowCasters.home(entry));
			if (section == null) {
				continue;
			}
			float x = (float) (section.x * 16 - camera.x) - more;
			float y = (float) (section.y * 16 - camera.y) - more;
			float z = (float) (section.z * 16 - camera.z) - more;
			float size = 16 + 2 * more;
			if (InView.isInView(volume, volume.length, x, y, z, x + size, y + size, z + size)) {
				return true;
			}
		}
		return false;
	}

	private void cullShadow(Vec3 camera, Matrix4f picture) {
		var passes = pack.passes;
		var volume = passes.everyShadow() ? new Vector4f[0] : ShadowVolume.planes(picture, passes.lightDirection());
		// Whatever the search counts on stays on the map until the next one, even if the camera is already next door
		float reach = shadowReach() + (this.reach.isIn(camera.x, camera.y, camera.z) ? 0 : 16);
		var lit = this.reach.light() != null && this.reach.light().holdsFor(light()) ? this.reach.lit() : null;
		int far = Rays.Light.sections(reach);
		blendedCasters.update(listedBlended, homes::at, camera, far, lit);
		blendsShadow = isAnyIn(volume, blendedCasters.entries, camera);
		if (!blendsShadow) {
			passes.noBlendedShadow();
		}
		if (casters.update(listed, homes::at, camera, far, lit)) {
			shadowCount = casters.entries.length;
			shadowOrder.ensure(4L * shadowCount, false);
			shadowOrder.write(casters.entries);
		}
		shadowCommands.ensure(((SHADOW_LISTS - 1L) * shadowCount + translucentCount) * COMMAND_BYTES, false);
		shadowLengths.clear();
		sections.bindStorage(0);
		shadowLengths.bindStorage(2);
		cullShadow.use();
		place(cullShadow, camera);
		cullShadow.set("PlaneCount", volume.length);
		cullShadow.set("Planes", volume);
		cullShadow.set("Reach", reach);
		cullShadow.set("Spare", pack.loose);
		cullShadow.set("Lit", passes.everyShadow() ? -1 : ShadowVolume.sides(passes.lightDirection()));
		for (int water = 0; water < 2; water++) {
			int count = water == 0 ? shadowCount : blendsShadow ? translucentCount : 0;
			if (count > 0) {
				(water == 0 ? shadowOrder : translucentOrder).bindStorage(1);
				shadowCommands.bindStorage(3);
				cullShadow.set("Total", count);
				cullShadow.set("Region", shadowCount);
				cullShadow.set("Water", water);
				GL43C.glDispatchCompute((count + 63) / 64, 1, 1);
			}
		}
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT);
	}

	private void drawLayer(int layer, long offset, int draws) {
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, draws, COMMAND_BYTES);
	}

	@Override
	void drawBlended(RenderType type, int layer, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (translucentCount == 0) {
			return;
		}
		if (pack != null) {
			var program = pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
			if (program != null) {
				bindPacked(program);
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
		prepareBlended(layer, view, projection, camera);
		if (direct) {
			drawRuns(layer, 0, drawCounts[layer]);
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
		GL45C.glBindTextureUnit(DEPTH_UNIT,
				pack == null ? Minecraft.getInstance().getMainRenderTarget().getDepthTextureId() : pack.passes.depthTexture());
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

	@Override
	Stream<Buffer> buffers() {
		return Stream
				.concat(super.buffers(),
						Stream.of(boxes, sections, marks, shadowCommands, shadowLengths, shadowOrder, opaqueOrder, translucentOrder, work,
								emptyFrame, blendedCommands, list, last.visible, last.frame, next.visible, next.frame)
								.filter(Objects::nonNull));
	}

	@Override
	void delete() {
		super.delete();
		if (stopwatch != null) {
			stopwatch.delete();
			draws.delete();
		}
		if (pack != null) {
			pack.delete();
		}
		GL30C.glDeleteVertexArrays(listArray);
		GL11C.glDeleteTextures(pyramid);
	}
}
