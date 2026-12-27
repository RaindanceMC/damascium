package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;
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
	private static final int MARK_BYTES = 4;
	/** Storage buffers a pack's vertex shader reads, and one that it writes. */
	private static final int PACK_BUFFERS = 6;
	/** After that the list of a view gets no shorter. See docs/PROOF.md, theorem 2. */
	static final int ENOUGH_TESTS = 2;
	/** The defines for {@link #listPrograms(boolean, boolean)}, in its order. */
	private static final List<String[]> LIST_USES = List.of(new String[] {"LISTED"}, new String[] {"LISTED", "CHANGED"},
			new String[] {"LISTED", "CLEAR"}, new String[] {"LISTED", "CHANGED", "CLEAR"});
	private static Boolean supportsPacks;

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

	/** What the frames found. */
	final VisibleQuads visible;
	private final Buffer translucentCommands = new Buffer(1 << 16);
	final int listArray = GL45C.glCreateVertexArrays();
	private final DepthTest depthTest;

	private Program cullOpaque;
	private Program cullTranslucent;
	/** One per opaque layer, see {@link #listPrograms(boolean, boolean)}. Null with a shader pack, which brings its own. */
	Program[][] listPrograms;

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

	/**
	 * So often in a row the last view was tested. The list holds all that is visible in it from the first time on, but what was hidden only
	 * by something new is left out from the second time on.
	 */
	int tests;
	/** The frame draws just what the last list says. */
	boolean isRepeated;
	/** The frame draws everything in view, hidden or not. */
	boolean isDirect;
	/** The last list may contain quads that are gone. */
	private boolean isAnyGone;
	/** Null for a shader pack, whose list has room for everything. */
	private final QuadTiles tiles;
	/** Sections that have some. Most worlds need nothing of all that comes with the layer. */
	private int withTripwire;
	/** Some opaque layers still wait for {@link #drawDeferred}. */
	private boolean hasDeferred;

	// The list of sections in reach

	/** By id the number of the last list that had it. */
	private int[] lastListOf = {};
	private int lists;
	/** Around everything opaque that may be drawn. */
	private final Extent extent = new Extent();

	ComputeRenderer(Grid grid, TerrainPasses passes) {
		super(grid, Buffer.limit() / BOX_BYTES, GL45C.glCreateVertexArrays(), passes == null);
		boxes = memory.share(BOX_BYTES);
		visible = new VisibleQuads(pickProgram(passes != null), memory.capacity(), capacityLimit);
		pack = passes == null ? null : new PackPainter(passes);
		tiles = pack == null ? new QuadTiles(drawTable) : null;
		depthTest = pack == null ? DepthTest.ofWind() : new DepthTest(pack.feedback);
		shadows = pack == null ? null : new ShadowMapRenderer(this, pack);
		marks = pack == null ? null : memory.share(MARK_BYTES);
		if (pack != null) {
			fetchCulling(true);
		} else {
			fetchPrograms();
		}
		draws = pack == null ? new RingBuffer(1 << 18) : null;
		stopwatch = pack == null ? new GpuStopwatch(trial::took) : null;
		describeCorners();
		writeIndices(QuadLists.CHUNK);
	}

	@Override
	void fetchPrograms() {
		super.fetchPrograms();
		// Called by the constructor of the other class as well
		if (visible != null) {
			listPrograms = LIST_USES.stream().map(defines -> TerrainPrograms.ofOpaqueLayers(pages, mood, defines))
					.toArray(Program[][]::new);
			fetchCulling((mood & Mood.SWAY) != 0);
		}
	}

	private void fetchCulling(boolean isLoose) {
		cullOpaque = cullProgram(isLoose, "OPAQUE");
		cullTranslucent = cullProgram(isLoose, "BLENDED");
		visible.pickWith(pickProgram(isLoose));
	}

	/** @param isLoose whether the corners move, by a shader pack or in the wind */
	private static Program cullProgram(boolean isLoose, String quads) {
		return isLoose ? Program.compute("cull", "LOOSE", quads) : Program.compute("cull", quads);
	}

	private static Program pickProgram(boolean isLoose) {
		return isLoose ? Program.compute("pick", "LOOSE") : Program.compute("pick");
	}

	/** @return in small steps what compiles everything that a renderer is going to ask for, see {@link ProgramPreparation} */
	static List<Runnable> preparation(boolean hasPack, int pages) {
		boolean isLoose = hasPack || Settings.get().plantSway > 0;
		int mood = Mood.expected(Settings.get());
		var steps = new ArrayList<Runnable>(List.of(() -> cullProgram(isLoose, "OPAQUE"), () -> cullProgram(isLoose, "BLENDED"),
				() -> pickProgram(isLoose), VisibleQuads::tallyProgram, DepthPyramid::shrink, DepthPyramid::shrinkFurther));
		if (hasPack) {
			steps.add(ShadowMapRenderer::cullProgram);
			return steps;
		}
		addPrograms(steps, pages, mood);
		if (Settings.get().heldLight > 0) {
			addPrograms(steps, pages, mood | Mood.LAMPS);
		}
		return steps;
	}

	private static void addPrograms(List<Runnable> steps, int pages, int mood) {
		for (var defines : LIST_USES) {
			steps.add(() -> TerrainPrograms.ofOpaqueLayers(pages, mood, defines));
		}
		steps.add(() -> TerrainPrograms.ofOpaqueLayers(pages, mood, "CLEAR"));
		steps.add(() -> TerrainPrograms.ofAllLayers(pages, mood));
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
	void grow(int capacity) {
		super.grow(capacity);
		visible.grow(capacity);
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
			marks.write((long) section.base * MARK_BYTES, mesh.marks);
		}
		// Packs read the translucent ones the same way
		writeOrigins(section, pack == null ? opaqueQuads : mesh.total);
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			section.layers[group / Quads.SIDES] += mesh.counts[group];
		}
		visible.listing.account(section.layers, 1);
		section.hasTripwire = mesh.counts[Mesh.TRIPWIRE] > 0;
		withTripwire += section.hasTripwire ? 1 : 0;
		return true;
	}

	/** Takes the quads of a section out of what the last frame found. */
	private void unlist(Section section) {
		if (section.opaque > 0) {
			visible.forget(section.base, section.opaque);
			isAnyGone = true;
		}
	}

	@Override
	void free(Section section) {
		unlist(section);
		if (tiles != null) {
			tiles.remove(section.id);
		}
		super.free(section);
		visible.listing.account(section.layers, -1);
		Arrays.fill(section.layers, 0);
		withTripwire -= section.hasTripwire ? 1 : 0;
		section.hasTripwire = false;
	}

	@Override
	void replace(int start, int[] quads, int[] newMarks) {
		super.replace(start, quads, newMarks);
		if (marks != null) {
			write(marks, (long) start * MARK_BYTES, newMarks);
		}
	}

	@Override
	void describe(Section section, Mesh mesh) {
		super.describe(section, mesh);
		if (tiles != null) {
			tiles.add(section.id);
		}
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
		boolean isSame = isSameView && !isChanged && isMain && !Mood.now().isMoving();
		isRepeated = isSame && tests >= ENOUGH_TESTS;
		if (isRepeated) {
			drawKnown(visible.last, false, 0, FIRST_DEFERRED, viewpoint);
			release();
			return;
		}
		trial.look(viewpoint.view());
		isDirect = !isMain || !isSame && trial.second();
		tests = isDirect ? 0 : isSame ? tests + 1 : 1;
		if (!isSame && isMain) {
			startTrial();
		}
		if (isDirect) {
			isChanged = false;
			listInView(viewpoint.camera());
			drawInView(0, FIRST_DEFERRED, viewpoint);
		} else {
			findVisible(viewpoint);
			visible.keep();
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
			findBeforeEdge(viewpoint);
		}
		if (step == PackPainter.Step.DEPTH) {
			step = PackPainter.Step.COLOR;
			drawKnown(visible.next, false, 0, Layer.OPAQUE, viewpoint);
		}
		pack.stopOpaque();
		visible.keep();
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
		findBeforeEdge(viewpoint);
		release();
		return true;
	}

	private void findBeforeEdge(Viewpoint viewpoint) {
		raiseEdge(true, viewpoint);
		findVisible(viewpoint);
		pack.lowerEdge();
	}

	/** Before opaque or translucent terrain of the picture is drawn. */
	void raiseEdge(boolean isOpaque, Viewpoint viewpoint) {
		sections.bindStorage(0);
		(isOpaque ? opaqueIds : translucentIds).bindStorage(1);
		pack.raiseEdge((isOpaque ? opaque : translucent).length, viewpoint);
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
		drawKnown(visible.last, isAnyGone, 0, FIRST_DEFERRED, viewpoint);
		isChanged = false;
		isAnyGone = false;
		if (tiles != null) {
			visible.listing.expect(tiles.most(frustum.planes, viewpoint.camera(), frustum.eye, Mood.now(), 0), System.nanoTime());
		}
		visible.begin();
		depthTest.look(depthTexture(), screenWidth(), screenHeight(), viewpoint);
		cullOpaque(viewpoint);
		cullTranslucent(viewpoint);
		origins.bindStorage(0);
		boxes.bindStorage(5);
		visible.pick(depthTest, viewpoint);
		drawNew(visible.next, 0, FIRST_DEFERRED, viewpoint);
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
			drawKnown(visible.last, false, FIRST_DEFERRED, Layer.OPAQUE, viewpoint);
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
		VisibleQuads.drawIndirect(firstDraws[layer] + (long) from * COMMAND_BYTES, to - from);
	}

	/** First step: which sections could be seen? */
	private void cullOpaque(Viewpoint viewpoint) {
		opaqueIds.bindStorage(1);
		cull(cullOpaque, isNear ? nearCount : opaque.length, visible.listing.blocks, viewpoint);
	}

	private void cullTranslucent(Viewpoint viewpoint) {
		translucentIds.bindStorage(1);
		translucentCommands.bindStorage(3);
		cull(cullTranslucent, translucent.length, translucent.length, viewpoint);
	}

	private void cull(Program program, int total, int region, Viewpoint viewpoint) {
		if (total == 0) {
			return;
		}
		sections.bindStorage(0);
		visible.bindWork();
		program.use();
		program.set("Total", total);
		program.set("Region", region);
		program.set("Planes", frustum.planes);
		depthTest.describe(program, viewpoint);
		GL43C.glDispatchCompute((total + 63) / 64, 1, 1);
	}

	/** Everything an earlier frame found. */
	private void drawKnown(VisibleQuads.Found found, boolean isAnyGone, int from, int to, Viewpoint viewpoint) {
		drawList(found, isAnyGone, from, to, viewpoint, layer -> VisibleQuads.draw(found, layer));
	}

	private void drawNew(VisibleQuads.Found found, int from, int to, Viewpoint viewpoint) {
		drawList(found, false, from, to, viewpoint, layer -> VisibleQuads.drawNew(found, layer));
	}

	private void drawList(VisibleQuads.Found found, boolean isAnyGone, int from, int to, Viewpoint viewpoint, IntConsumer draw) {
		if (pack != null) {
			drawPacked(found, isAnyGone, viewpoint, draw);
			return;
		}
		if (found.chunks == 0) {
			return;
		}
		var programs = listPrograms(isAnyGone, extent.farthest(viewpoint.camera()) < fogFreeDistance());
		for (int layer = from; layer < to; layer++) {
			Layer.type(layer).setupRenderState();
			prepare(programs[layer], layer, viewpoint);
			origins.bindStorage(1);
			visible.list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			draw.accept(layer);
			Layer.type(layer).clearRenderState();
		}
	}

	private void drawPacked(VisibleQuads.Found found, boolean isAnyGone, Viewpoint viewpoint, IntConsumer draw) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, viewpoint);
			if (program != null && found.chunks > 0) {
				program.set("damascium_Changed", isAnyGone ? 1 : 0);
				bindForPack(program);
				visible.list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				found.visible.bindStorage(TerrainPasses.FIRST_STORAGE + 4);
				pack.feedback.probe(program, viewpoint);
				draw.accept(layer);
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

	@Override
	void drawTranslucent(RenderType type, int layer, Viewpoint viewpoint) {
		if (translucent.length == 0 || layer == Layer.TRIPWIRE && withTripwire == 0) {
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
		raiseEdge(false, viewpoint);
		var program = pack.begin(layer, PackPainter.Step.BOTH, viewpoint);
		if (program != null) {
			bindForPack(program);
			drawVisibleTranslucent(layer);
		}
		pack.end(layer);
		pack.lowerEdge();
		release();
	}

	/** Draws the sections that {@link #cullTranslucent} found. */
	private void drawVisibleTranslucent(int layer) {
		translucentCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
		long offset = (long) (layer - Layer.TRANSLUCENT) * translucent.length * COMMAND_BYTES;
		VisibleQuads.drawIndirect(offset, translucent.length);
	}

	private int screenWidth() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().width : pack.passes.width();
	}

	private int screenHeight() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().height : pack.passes.height();
	}

	private int depthTexture() {
		return pack == null ? Minecraft.getInstance().getMainRenderTarget().getDepthTextureId() : pack.passes.depthTexture();
	}

	@Override
	Stream<Buffer> buffers() {
		var own = Stream.of(boxes, marks, sections, opaqueIds, translucentIds, translucentCommands);
		var ofShadows = shadows == null ? Stream.<Buffer>empty() : shadows.buffers();
		return Stream.of(super.buffers(), own, visible.buffers(), ofShadows).flatMap(buffers -> buffers).filter(Objects::nonNull);
	}

	@Override
	void follow(TerrainPasses next) {
		pack.follow(next);
	}

	@Override
	void delete() {
		super.delete();
		if (stopwatch != null) {
			draws.delete();
		}
		if (pack != null) {
			pack.delete();
		}
		GL30C.glDeleteVertexArrays(listArray);
		depthTest.delete();
	}
}
