package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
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
 * <p>In a forest nine out of ten quads that face the camera are hidden by others. So each frame first draws exactly the quads that were
 * visible in the last one, then tests every other quad against their depth and draws what turned out to be visible, too. Nothing is ever
 * missing, and hardly anything is drawn in vain. While neither the view nor the world changes, the same draws give the same picture and all
 * of the testing is skipped. Where so little is hidden that the testing costs more than it saves, frames go without it.
 */
final class ComputeRenderer extends TerrainRenderer {
	private static final int SECTION_BYTES = 80;
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	private static final int BOX_BYTES = 8;
	/** Beyond the texture units Minecraft keeps track of, and those in {@link TerrainRenderer}. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;
	/** Storage buffers a pack's vertex shader reads, and one that it writes. */
	private static final int PACK_BUFFERS = 6;
	private static Boolean supportsPacks;

	/** What one frame found visible. */
	private final class Found {
		/** One bit per quad. */
		final Buffer visible = new Buffer((long) arena.capacity() / Quads.BLOCK * 4);
		/** Counters and draws, see frame.glsl. */
		final Buffer frame = new Buffer(1 << 12);
		int chunks;

		Found() {
			visible.clear();
		}
	}

	// About each quad or section

	private final Buffer boxes;
	/** One {@link Mark} per quad, only for shader packs. */
	private final Buffer marks;
	final Buffer sections = new Buffer(1 << 16);
	/** Homes of the sections in reach. */
	private final Buffer opaqueOrder = new Buffer(1 << 16);
	final Buffer translucentOrder = new Buffer(1 << 14);

	// What the shaders tell each other, and the draws

	private final Buffer work = new Buffer(1 << 16);
	/** The visible quads of the last tested frame, until this one writes its own. */
	private final Buffer list;
	/** What the last frame found, and what this one does. They take turns. */
	private Found last;
	private Found next;
	private final Buffer emptyFrame = new Buffer(1 << 12);
	private final Buffer blendedCommands = new Buffer(1 << 16);
	private final int listArray = GL45C.glCreateVertexArrays();
	private final QuadLists listing = new QuadLists();
	private final DepthPyramid pyramid = new DepthPyramid(DEPTH_UNIT, PYRAMID_UNIT);

	private final Program cullOpaque;
	private final Program cullBlended;
	private final Program pick;
	private final Program tally = Program.compute("tally");
	/** One per layer. The programs to draw with are null with a shader pack, which brings its own. */
	private final Program[] opaque;
	/** For the list of the last frame if some of its quads are gone since. */
	private final Program[] changedOpaque;
	/** The same two for frames in which everything is in front of the fog. */
	private final Program[] clearOpaque;
	private final Program[] clearChangedOpaque;

	// With a shader pack, null without

	private final PackPainter pack;
	private final ShadowMapRenderer shadows;
	private PackPainter.Step step = PackPainter.Step.BOTH;
	/** Whether {@link #drawEarly} has chosen the step of this picture already. */
	private boolean isChosen;

	// Frames without any test, only without a shader pack

	/** Draws that the processor wrote, null with a shader pack. */
	private final RingBuffer draws;
	/** Where those of each layer begin. */
	private final long[] drawsOf = new long[Layer.COUNT];
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch;

	// The frame at hand

	/** The last list holds all that is visible in the last view. */
	private boolean isTested;
	/** The frame draws just what the last list says. */
	private boolean isRepeated;
	/** The frame draws everything in view, hidden or not. */
	private boolean isDirect;
	/** The last list may contain quads that are gone. */
	private boolean isAnyGone;
	/** The last opaque layer still waits for {@link #drawLeftovers}. */
	private boolean hasLeftovers;
	private Matrix4f projection;
	private float[] magnitude;
	private float[] depthOf;
	/** What the card rounds corners to, in pixels. */
	private final float snap = 1F / (1 << GL11C.glGetInteger(GL11C.GL_SUBPIXEL_BITS));

	/** By home the number of the last list that had it. */
	private int[] listOf = {};
	private int lists;
	/** Around everything opaque that may be drawn. */
	private final Extent extent = new Extent();

	ComputeRenderer(Grid grid, TerrainPasses passes) {
		super(grid, Buffer.limit() / BOX_BYTES, GL45C.glCreateVertexArrays(), passes == null);
		boxes = Buffer.large((long) arena.capacity() * BOX_BYTES, (long) most * BOX_BYTES);
		list = Buffer.large(1 << 16, 4L * most);
		last = new Found();
		next = new Found();
		pack = passes == null ? null : new PackPainter(passes);
		shadows = pack == null ? null : new ShadowMapRenderer(this, pack);
		marks = pack == null ? null : Buffer.large(4L * arena.capacity(), 4L * most);
		String[] loose = pack == null ? new String[0] : new String[] {"LOOSE"};
		cullOpaque = Program.compute("cull", with("OPAQUE", loose));
		cullBlended = Program.compute("cull", with("BLENDED", loose));
		pick = Program.compute("pick", loose);
		opaque = pack == null ? opaque(pages, "LISTED") : null;
		changedOpaque = pack == null ? opaque(pages, "LISTED", "CHANGED") : null;
		clearOpaque = pack == null ? opaque(pages, "LISTED", "CLEAR") : null;
		clearChangedOpaque = pack == null ? opaque(pages, "LISTED", "CHANGED", "CLEAR") : null;
		draws = pack == null ? new RingBuffer(1 << 18) : null;
		stopwatch = pack == null ? new GpuStopwatch(trial::took) : null;
		describeCorners();
		index(QuadLists.CHUNK);
	}

	/** Attribute 0 is a corner, attribute 1 the place of its section, the same for a whole draw. */
	private void describeCorners() {
		GL45C.glEnableVertexArrayAttrib(vertexArray, 0);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 0, 4, GL11C.GL_UNSIGNED_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 0, 0);
		GL45C.glEnableVertexArrayAttrib(vertexArray, 1);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 1, 3, GL11C.GL_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 1, 1);
		GL45C.glVertexArrayBindingDivisor(vertexArray, 1, 1);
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
			supportsPacks = !GpuFeatures.OLD && GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= PACK_BUFFERS
					&& GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) >= TerrainPasses.FIRST_STORAGE + PACK_BUFFERS;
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
			isAnyGone = true;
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
	void list(Reach.Result reach, byte[] content, Section[] all) {
		int[] before = listed;
		super.list(reach, content, all);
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
		hasLeftovers = true;
		// The pyramid and what the last tested frame found belong to Minecraft's main target
		boolean isMain = DrawTarget.isMain();
		boolean isSame = sameView && !changed && isMain;
		isRepeated = isSame && isTested;
		if (isRepeated) {
			drawKnown(last, false, 0, AT_ONCE, view, projection, camera);
			release();
			return;
		}
		trial.look(view);
		isDirect = !isMain || !isSame && trial.second();
		isTested = !isDirect;
		if (!isSame && isMain) {
			startTrial();
		}
		if (isDirect) {
			changed = false;
			listInView(camera);
			drawInView(0, AT_ONCE, view, projection, camera);
		} else {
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
		isAnyGone = true;
		isChosen = false;
	}

	/** Draws what the last picture found, then finds out what else can be seen and draws that. */
	private void find(Matrix4f view, Matrix4f projection, Vec3 camera) {
		magnitude = CameraPrecision.magnitude(view, projection);
		this.projection = projection;
		depthOf = CameraPrecision.depthOf(projection);
		drawKnown(last, isAnyGone, 0, AT_ONCE, view, projection, camera);
		changed = false;
		isAnyGone = false;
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
		if (!hasLeftovers || AT_ONCE == Layer.OPAQUE || pack != null) {
			return;
		}
		hasLeftovers = false;
		if (isDirect && !isRepeated) {
			drawInView(AT_ONCE, Layer.OPAQUE, view, projection, camera);
		} else {
			drawKnown(last, false, AT_ONCE, Layer.OPAQUE, view, projection, camera);
		}
		endTrial(Layer.OPAQUE);
		release();
	}

	private void startTrial() {
		if (trial.wantsTime()) {
			stopwatch.start(isDirect);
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
		drawIndirect(drawsOf[layer] + (long) from * COMMAND_BYTES, to - from);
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
		program.set("Levels", DepthPyramid.LEVELS);
	}

	/** Everything an earlier frame found. */
	private void drawKnown(Found found, boolean isAnyGone, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (found.chunks > 0 || pack != null) {
			drawList(found, isAnyGone, 0, 2 * found.chunks, from, to, view, projection, camera);
		}
	}

	private void drawNew(Found found, int from, int to, Matrix4f view, Matrix4f projection, Vec3 camera) {
		drawList(found, false, found.chunks, found.chunks, from, to, view, projection, camera);
	}

	private void drawList(Found found, boolean isAnyGone, int firstDraw, int draws, int from, int to, Matrix4f view, Matrix4f projection,
			Vec3 camera) {
		if (pack != null) {
			drawPacked(found, isAnyGone, firstDraw, draws, view, projection, camera);
			return;
		}
		RenderType[] types = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()};
		boolean isClear = extent.farthest(camera) < clearTo();
		var programs = isClear ? (isAnyGone ? clearChangedOpaque : clearOpaque) : (isAnyGone ? changedOpaque : opaque);
		for (int layer = from; layer < to; layer++) {
			types[layer].setupRenderState();
			prepare(programs[layer], view, projection, camera);
			blocks.bindStorage(1);
			list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawIndirect(QuadLists.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			types[layer].clearRenderState();
		}
	}

	private void drawPacked(Found found, boolean isAnyGone, int firstDraw, int draws, Matrix4f view, Matrix4f projection, Vec3 camera) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, view, projection, camera);
			if (program != null && draws > 0) {
				program.set("damascium_Changed", isAnyGone ? 1 : 0);
				bindForPack(program);
				list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				found.visible.bindStorage(TerrainPasses.FIRST_STORAGE + 4);
				found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
				drawIndirect(QuadLists.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			}
			pack.end(layer);
		}
	}

	/** Shows a program of the pack where all quads are, and how draws reach them. */
	void bindForPack(Program program) {
		corners.bind(program, TerrainPasses.FIRST_STORAGE, "damascium_Corners");
		blocks.bindStorage(TerrainPasses.FIRST_STORAGE + 1);
		marks.bindStorage(TerrainPasses.FIRST_STORAGE + 2);
		bindVertexArray(listArray);
	}

	/** One layer as the light of a shader pack sees it, see {@link ShadowMapRenderer#draw}. */
	void drawShadow(int layer, Matrix4f view, Matrix4f projection, Vec3 camera, Matrix4f picture) {
		shadows.draw(layer, view, projection, camera, picture);
	}

	@Override
	Rays.Light light() {
		return shadows == null ? null : shadows.light();
	}

	/** @param offset of the first draw in the buffer that is bound for them */
	private static void drawIndirect(long offset, int draws) {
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
				bindForPack(program);
				drawBlended(layer);
			}
			pack.end(layer);
			release();
			return;
		}
		if (isDirect && drawCounts[layer] == 0) {
			return;
		}
		type.setupRenderState();
		prepareBlended(layer, view, projection, camera);
		if (isDirect) {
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
		drawIndirect(offset, translucentCount);
	}

	private int screenWidth() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().width : pack.passes.width();
	}

	private int screenHeight() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().height : pack.passes.height();
	}

	private void buildPyramid() {
		int depth = pack == null ? Minecraft.getInstance().getMainRenderTarget().getDepthTextureId() : pack.passes.depthTexture();
		pyramid.build(depth, screenWidth(), screenHeight());
	}

	@Override
	Stream<Buffer> buffers() {
		var own = Stream.of(boxes, marks, sections, opaqueOrder, translucentOrder, work, list, last.visible, last.frame, next.visible,
				next.frame, emptyFrame, blendedCommands);
		var ofShadows = shadows == null ? Stream.<Buffer>empty() : shadows.buffers();
		return Stream.of(super.buffers(), own, ofShadows).flatMap(buffers -> buffers).filter(Objects::nonNull);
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
		pyramid.delete();
	}
}
