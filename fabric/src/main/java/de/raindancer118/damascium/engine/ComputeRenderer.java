package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
	private static final int SECTION_BYTES = 76;
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	private static final int BOX_BYTES = 8;
	/** Beyond the texture units Minecraft keeps track of, and those in {@link TerrainRenderer}. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;
	/** Storage buffers a pack's vertex shader reads, and one that it writes. */
	private static final int PACK_BUFFERS = 6;
	/** The defines for {@link #listPrograms(boolean, boolean)}, in its order. */
	private static final List<String[]> LIST_USES = List.of(new String[] {"LISTED"}, new String[] {"LISTED", "CHANGED"},
			new String[] {"LISTED", "CLEAR"}, new String[] {"LISTED", "CHANGED", "CLEAR"});
	private static Boolean supportsPacks;

	/** What one frame found visible. */
	final class Found {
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
	/** What cull.csh knows about each section, by its id. */
	final Buffer sections = new Buffer(1 << 16);
	/** What {@link #opaque} and {@link #translucent} hold. */
	private final Buffer opaqueIds = new Buffer(1 << 16);
	final Buffer translucentIds = new Buffer(1 << 14);

	// What the shaders tell each other, and the draws

	private final Buffer work = new Buffer(1 << 16);
	/** The visible quads of the last tested frame, until this one writes its own. */
	private final Buffer list;
	/** What the last frame found, and what this one does. They take turns. */
	Found last;
	private Found next;
	private final Buffer emptyFrame = new Buffer(1 << 12);
	private final Buffer translucentCommands = new Buffer(1 << 16);
	final int listArray = GL45C.glCreateVertexArrays();
	private final QuadLists listing = new QuadLists();
	private final DepthPyramid pyramid = new DepthPyramid(DEPTH_UNIT, PYRAMID_UNIT);

	private final Program cullOpaque;
	private final Program cullTranslucent;
	private final Program pick;
	private final Program tally = tallyProgram();
	/** One per opaque layer, see {@link #listPrograms(boolean, boolean)}. Null with a shader pack, which brings its own. */
	final Program[][] listPrograms;

	// With a shader pack, null without

	final PackPainter pack;
	final ShadowMapRenderer shadows;
	PackPainter.Step step = PackPainter.Step.BOTH;
	/** Whether {@link #drawEarly} has chosen the step of this picture already. */
	boolean isChosen;

	// Frames without any test, only without a shader pack

	/** Draws that the processor wrote, null with a shader pack. */
	private final RingBuffer draws;
	/** Where those of each layer begin, in bytes. */
	private final long[] firstDraws = new long[Layer.COUNT];
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch;

	// The frame at hand

	/** The last list holds all that is visible in the last view. */
	boolean isTested;
	/** The frame draws just what the last list says. */
	boolean isRepeated;
	/** The frame draws everything in view, hidden or not. */
	boolean isDirect;
	/** The last list may contain quads that are gone. */
	private boolean isAnyGone;
	/** Some opaque layers still wait for {@link #drawDeferred}. */
	private boolean hasDeferred;
	/** What the card rounds corners to, in pixels. */
	private final float snap = 1F / (1 << GL11C.glGetInteger(GL11C.GL_SUBPIXEL_BITS));

	// The list of sections in reach

	/** By id the number of the last list that had it. */
	private int[] lastListOf = {};
	private int lists;
	/** Around everything opaque that may be drawn. */
	private final Extent extent = new Extent();

	ComputeRenderer(Grid grid, TerrainPasses passes) {
		super(grid, Buffer.limit() / BOX_BYTES, GL45C.glCreateVertexArrays(), passes == null);
		boxes = Buffer.large((long) arena.capacity() * BOX_BYTES, (long) capacityLimit * BOX_BYTES);
		list = Buffer.large(1 << 16, 4L * capacityLimit);
		last = new Found();
		next = new Found();
		pack = passes == null ? null : new PackPainter(passes);
		shadows = pack == null ? null : new ShadowMapRenderer(this, pack);
		marks = pack == null ? null : Buffer.large(4L * arena.capacity(), 4L * capacityLimit);
		cullOpaque = cullProgram(pack != null, "OPAQUE");
		cullTranslucent = cullProgram(pack != null, "BLENDED");
		pick = pickProgram(pack != null);
		listPrograms = pack == null
				? LIST_USES.stream().map(defines -> TerrainPrograms.ofOpaqueLayers(pages, defines)).toArray(Program[][]::new)
				: null;
		draws = pack == null ? new RingBuffer(1 << 18) : null;
		stopwatch = pack == null ? new GpuStopwatch(trial::took) : null;
		describeCorners();
		writeIndices(QuadLists.CHUNK);
	}

	/** Packs move the corners. */
	private static Program cullProgram(boolean hasPack, String quads) {
		return hasPack ? Program.compute("cull", "LOOSE", quads) : Program.compute("cull", quads);
	}

	private static Program pickProgram(boolean hasPack) {
		return hasPack ? Program.compute("pick", "LOOSE") : Program.compute("pick");
	}

	private static Program tallyProgram() {
		return Program.compute("tally");
	}

	/** @return in small steps what compiles everything that a renderer is going to ask for, see {@link ProgramPreparation} */
	static List<Runnable> preparation(boolean hasPack, int pages) {
		var steps = new ArrayList<Runnable>(List.of(() -> cullProgram(hasPack, "OPAQUE"), () -> cullProgram(hasPack, "BLENDED"),
				() -> pickProgram(hasPack), ComputeRenderer::tallyProgram, DepthPyramid::shrink, DepthPyramid::shrinkFurther));
		if (hasPack) {
			steps.add(ShadowMapRenderer::cullProgram);
			return steps;
		}
		for (var defines : LIST_USES) {
			steps.add(() -> TerrainPrograms.ofOpaqueLayers(pages, defines));
		}
		steps.add(() -> TerrainPrograms.ofOpaqueLayers(pages, "CLEAR"));
		steps.add(() -> TerrainPrograms.ofAllLayers(pages));
		return steps;
	}

	/**
	 * @param isAnyGone whether some quads on the list may be gone, so that each has to be looked up
	 * @param isFogFree whether everything is in front of the fog
	 */
	private Program[] listPrograms(boolean isAnyGone, boolean isFogFree) {
		return listPrograms[(isAnyGone ? 1 : 0) + (isFogFree ? 2 : 0)];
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
	void attachBuffers() {
		GL45C.glVertexArrayVertexBuffer(vertexArray, 0, corners.buffer.id(), 0, 4 * Quads.CORNER_INTS);
		GL45C.glVertexArrayVertexBuffer(vertexArray, 1, sections.id(), 0, SECTION_BYTES);
		GL45C.glVertexArrayElementBuffer(vertexArray, indices.id());
		GL45C.glVertexArrayElementBuffer(listArray, indices.id());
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
		writeOrigins(section, pack == null ? opaqueQuads : mesh.total);
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			section.layers[group / Quads.SIDES] += mesh.counts[group];
		}
		listing.account(section.layers, 1);
		return true;
	}

	/** Takes the quads of a section out of what the last frame found. */
	private void unlist(Section section) {
		if (section.opaque > 0) {
			last.visible.clear((long) section.base / Quads.BLOCK * 4, 4L * Quads.whole(section.opaque) / Quads.BLOCK);
			isAnyGone = true;
		}
	}

	@Override
	void free(Section section) {
		unlist(section);
		super.free(section);
		listing.account(section.layers, -1);
		Arrays.fill(section.layers, 0);
	}

	@Override
	void replace(int start, int[] quads, int[] newMarks) {
		super.replace(start, quads, newMarks);
		if (marks != null) {
			write(marks, 4L * start, newMarks);
		}
	}

	@Override
	void describe(Section section, Mesh mesh) {
		super.describe(section, mesh);
		long offset = (long) section.id * SECTION_BYTES;
		if (sections.ensure(offset + SECTION_BYTES, true)) {
			attachBuffers();
		}
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.calloc(SECTION_BYTES);
			data.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(mesh.low).putInt(mesh.high)
					.putInt(section.base);
			for (int count : mesh.counts) {
				data.putShort((short) count);
			}
			data.putInt(SECTION_BYTES - 4, mesh.leaks);
			data.clear();
			sections.write(offset, data);
		}
	}

	@Override
	void forget(int id) {
		sections.clear((long) id * SECTION_BYTES, SECTION_BYTES);
	}

	@Override
	void list(Reachable reach, byte[] content, Section[] all) {
		int[] before = opaque;
		super.list(reach, content, all);
		unlistMissing(before);
		opaqueIds.ensure(4L * opaque.length, false);
		opaqueIds.write(opaque);
		translucentIds.ensure(4L * translucent.length, false);
		translucentIds.write(translucent);
		translucentCommands.ensure(2L * translucent.length * COMMAND_BYTES, false);
	}

	/** What left the reach must not be drawn once more, only because the last frame found it. */
	private void unlistMissing(int[] before) {
		lists++;
		if (lastListOf.length < ids.limit()) {
			lastListOf = Arrays.copyOf(lastListOf, ids.limit() + ids.limit() / 2);
		}
		extent.clear();
		for (int id : opaque) {
			lastListOf[id] = lists;
			var section = ids.get(id);
			if (section != null) {
				extent.add(section.x << 4, section.y << 4, section.z << 4);
			}
		}
		for (int id : before) {
			var section = ids.get(id);
			if (lastListOf[id] != lists && section != null) {
				unlist(section);
			}
		}
	}

	/** Draws all opaque terrain and works out which translucent sections are visible. */
	@Override
	void drawOpaque(Viewpoint viewpoint) {
		if (isEmpty()) {
			return;
		}
		if (pack != null) {
			drawWithPack(viewpoint);
			return;
		}
		hasDeferred = FIRST_DEFERRED < Layer.OPAQUE;
		// The pyramid and what the last tested frame found belong to Minecraft's main target
		boolean isMain = DrawTarget.isMain();
		boolean isSame = isSameView && !isChanged && isMain;
		isRepeated = isSame && isTested;
		if (isRepeated) {
			drawKnown(last, false, 0, FIRST_DEFERRED, viewpoint);
			release();
			return;
		}
		trial.look(viewpoint.view());
		isDirect = !isMain || !isSame && trial.second();
		isTested = !isDirect;
		if (!isSame && isMain) {
			startTrial();
		}
		if (isDirect) {
			isChanged = false;
			listInView(viewpoint.camera());
			drawInView(0, FIRST_DEFERRED, viewpoint);
		} else {
			findVisible(viewpoint);
			keepFound();
		}
		endTrial(FIRST_DEFERRED);
		release();
	}

	private boolean isEmpty() {
		return opaque.length + translucent.length == 0;
	}

	/** What packs move changes from picture to picture, so every one is tested. */
	private void drawWithPack(Viewpoint viewpoint) {
		boolean isDepthThere = isChosen && step == PackPainter.Step.DEPTH;
		if (!isChosen) {
			step = pack.startOpaque(viewpoint.view()) ? PackPainter.Step.DEPTH : PackPainter.Step.BOTH;
		}
		isChosen = false;
		if (!isDepthThere) {
			findVisible(viewpoint);
		}
		if (step == PackPainter.Step.DEPTH) {
			step = PackPainter.Step.COLOR;
			drawKnown(next, false, 0, Layer.OPAQUE, viewpoint);
		}
		pack.stopOpaque();
		keepFound();
		release();
	}

	/** @return whether the depth of all opaque terrain is there now, {@link #drawOpaque} only adds the colors then */
	boolean drawEarly(Viewpoint viewpoint) {
		if (isEmpty()) {
			return false;
		}
		isChosen = true;
		if (!pack.startOpaque(viewpoint.view())) {
			step = PackPainter.Step.BOTH;
			return false;
		}
		step = PackPainter.Step.DEPTH;
		findVisible(viewpoint);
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
	private void findVisible(Viewpoint viewpoint) {
		drawKnown(last, isAnyGone, 0, FIRST_DEFERRED, viewpoint);
		isChanged = false;
		isAnyGone = false;
		clearNext();
		buildPyramid();
		var precision = new CameraPrecision(viewpoint);
		cullOpaque(viewpoint, precision);
		cullTranslucent(viewpoint, precision);
		pick(viewpoint, precision);
		drawNew(next, 0, FIRST_DEFERRED, viewpoint);
	}

	/** Makes room for what this frame finds. */
	private void clearNext() {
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
	}

	/** The next picture starts with what this one found. */
	private void keepFound() {
		// Buffers are cleared, copied and grown between frames, after what the shaders wrote
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		var found = next;
		next = last;
		last = found;
	}

	/** By now it is known what of it can be seen. Packs get all layers at once. */
	@Override
	void drawDeferred(Viewpoint viewpoint) {
		if (!hasDeferred) {
			return;
		}
		hasDeferred = false;
		if (isDirect && !isRepeated) {
			drawInView(FIRST_DEFERRED, Layer.OPAQUE, viewpoint);
		} else {
			drawKnown(last, false, FIRST_DEFERRED, Layer.OPAQUE, viewpoint);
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
		int at = draws.take(findInView(camera) * COMMAND_BYTES, 4);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			firstDraws[layer] = at;
			writeDraws(layer, draws.address(at), 0);
			at += drawCounts[layer] * COMMAND_BYTES;
		}
	}

	@Override
	void drawRuns(int layer, int from, int to) {
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, draws.id());
		drawIndirect(firstDraws[layer] + (long) from * COMMAND_BYTES, to - from);
	}

	/** First step: which sections could be seen? */
	private void cullOpaque(Viewpoint viewpoint, CameraPrecision precision) {
		opaqueIds.bindStorage(1);
		work.bindStorage(5);
		cull(cullOpaque, isNear ? nearCount : opaque.length, listing.blocks, viewpoint, precision);
	}

	private void cullTranslucent(Viewpoint viewpoint, CameraPrecision precision) {
		translucentIds.bindStorage(1);
		translucentCommands.bindStorage(3);
		cull(cullTranslucent, translucent.length, translucent.length, viewpoint, precision);
	}

	private void cull(Program program, int total, int region, Viewpoint viewpoint, CameraPrecision precision) {
		if (total == 0) {
			return;
		}
		sections.bindStorage(0);
		next.frame.bindStorage(4);
		program.use();
		program.set("Total", total);
		program.set("Region", region);
		program.set("Planes", frustum.planes);
		program.set("Eye", frustum.eye.x, frustum.eye.y, frustum.eye.z);
		describeView(program, viewpoint, precision);
		GL43C.glDispatchCompute((total + 63) / 64, 1, 1);
	}

	/** Second step: which quads of these? */
	private void pick(Viewpoint viewpoint, CameraPrecision precision) {
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		origins.bindStorage(0);
		work.bindStorage(1);
		next.visible.bindStorage(2);
		list.bindStorage(3);
		next.frame.bindStorage(4);
		boxes.bindStorage(5);
		last.visible.bindStorage(6);
		pick.use();
		pick.set("Region", listing.blocks);
		pick.set("ListStarts", listing.starts[0], listing.starts[1], listing.starts[2], listing.starts[3]);
		describeView(pick, viewpoint, precision);
		next.frame.bind(GL43C.GL_DISPATCH_INDIRECT_BUFFER);
		GL43C.glDispatchComputeIndirect(0);
		GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		tally.use();
		tally.set("Chunks", listing.chunks);
		GL43C.glDispatchCompute((6 * listing.chunks + 31) / 32, 1, 1);
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
	}

	/** Tells a compute shader how to find a place on the screen, and how far off its answer may be. */
	private void describeView(Program program, Viewpoint viewpoint, CameraPrecision precision) {
		viewpoint.setCamera(program, "CameraBlock", "CameraOffset");
		if (pack != null) {
			pack.allowMovement(program, viewpoint.projection());
		}
		program.set("ViewProjection", frustum.matrix);
		program.set("Magnitude", precision.magnitude);
		program.set("DepthOf", precision.depthOf[0], precision.depthOf[1]);
		program.set("Snap", snap);
		program.set("ScreenSize", (float) screenWidth(), screenHeight());
		program.set("Pyramid", PYRAMID_UNIT);
		program.set("Levels", DepthPyramid.LEVELS);
	}

	/** Everything an earlier frame found. */
	private void drawKnown(Found found, boolean isAnyGone, int from, int to, Viewpoint viewpoint) {
		if (found.chunks > 0 || pack != null) {
			drawList(found, isAnyGone, 0, 2 * found.chunks, from, to, viewpoint);
		}
	}

	private void drawNew(Found found, int from, int to, Viewpoint viewpoint) {
		drawList(found, false, found.chunks, found.chunks, from, to, viewpoint);
	}

	private void drawList(Found found, boolean isAnyGone, int firstDraw, int draws, int from, int to, Viewpoint viewpoint) {
		if (pack != null) {
			drawPacked(found, isAnyGone, firstDraw, draws, viewpoint);
			return;
		}
		var programs = listPrograms(isAnyGone, extent.farthest(viewpoint.camera()) < fogFreeDistance());
		for (int layer = from; layer < to; layer++) {
			Layer.type(layer).setupRenderState();
			prepare(programs[layer], viewpoint);
			origins.bindStorage(1);
			list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawIndirect(QuadLists.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			Layer.type(layer).clearRenderState();
		}
	}

	private void drawPacked(Found found, boolean isAnyGone, int firstDraw, int draws, Viewpoint viewpoint) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, viewpoint);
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
		origins.bindStorage(TerrainPasses.FIRST_STORAGE + 1);
		marks.bindStorage(TerrainPasses.FIRST_STORAGE + 2);
		bindVertexArray(listArray);
	}

	/** One layer as the light of a shader pack sees it, see {@link ShadowMapRenderer#draw}. */
	void drawShadow(int layer, Viewpoint light, Matrix4f picture) {
		shadows.draw(layer, light, picture);
	}

	@Override
	ShadowLight light() {
		return shadows == null ? null : shadows.light();
	}

	/** @param offset of the first draw in the buffer that is bound for them */
	private static void drawIndirect(long offset, int draws) {
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, draws, COMMAND_BYTES);
	}

	@Override
	void drawTranslucent(RenderType type, int layer, Viewpoint viewpoint) {
		if (translucent.length == 0) {
			return;
		}
		if (pack != null) {
			drawPackedTranslucent(layer, viewpoint);
			return;
		}
		if (isDirect && drawCounts[layer] == 0) {
			return;
		}
		type.setupRenderState();
		prepareTranslucent(layer, viewpoint);
		if (isDirect) {
			drawRuns(layer, 0, drawCounts[layer]);
		} else {
			drawVisibleTranslucent(layer);
		}
		release();
		type.clearRenderState();
	}

	private void drawPackedTranslucent(int layer, Viewpoint viewpoint) {
		var program = pack.begin(layer, PackPainter.Step.BOTH, viewpoint);
		if (program != null) {
			bindForPack(program);
			drawVisibleTranslucent(layer);
		}
		pack.end(layer);
		release();
	}

	/** Draws the sections that {@link #cullTranslucent} found. */
	private void drawVisibleTranslucent(int layer) {
		translucentCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
		long offset = (long) (layer - Layer.TRANSLUCENT) * translucent.length * COMMAND_BYTES;
		drawIndirect(offset, translucent.length);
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
		var own = Stream.of(boxes, marks, sections, opaqueIds, translucentIds, work, list, last.visible, last.frame, next.visible,
				next.frame, emptyFrame, translucentCommands);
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
