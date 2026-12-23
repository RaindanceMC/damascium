package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.batch.Ring;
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
final class Gpu extends Card {
	private static final int SECTION_BYTES = 80;
	private static final int COMMAND_BYTES = Listing.COMMAND_BYTES;
	private static final int BOX_BYTES = 8;
	/** Beyond the texture units Minecraft keeps track of, and those in {@link Card}. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;
	private static final int LEVELS = 6;
	/** Two runs of the solid layer, then one per layer. See cull.csh */
	private static final int SHADOW_LISTS = 5;
	private static Boolean supportsPacks;

	private final Buffer boxes;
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
	private final int listArray = GL45C.glCreateVertexArrays();
	private final Program cullOpaque;
	private final Program cullBlended;
	private final Program pick;
	private final Program tally = Program.compute("tally");
	private final Program shrink = Program.compute("pyramid");
	private final Program shrinkFurther = Program.compute("pyramid", "CONTINUED");
	private final Program[] opaque = new Program[Layer.OPAQUE];
	/** For the list of the last frame if some of its quads are gone since. */
	private final Program[] changedOpaque = new Program[Layer.OPAQUE];
	/** null as long as there is no shader pack. Those bring their own programs in place of the last ones. */
	private final PackPainter pack;
	private PackPainter.Step step = PackPainter.Step.BOTH;
	private final Program cullShadow;
	/** The card can read how many draws there are, so those with nothing to draw do not even get into the list. */
	private final boolean counted;
	private final Buffer shadowLengths = new Buffer(Listing.COUNTER_BYTES * SHADOW_LISTS);
	/** For frames without any test. null with shader packs. */
	private final Ring draws;
	private final long[] drawsOf = new long[Layer.COUNT];
	private final Trial trial = new Trial();
	private final Stopwatch stopwatch;
	private int pyramid;
	private int pyramidWidth;
	private int pyramidHeight;
	private final Listing listing = new Listing();
	/** Whether the last list holds all that is visible in the last view, and how this frame uses it: draws just that or does without. */
	private boolean tested;
	private boolean repeated;
	private boolean direct;
	/** The last search that reached each slot. */
	private final int[] reachOf;
	private int reaches;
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
		final Buffer list = new Buffer(1 << 20);
		final Buffer frame = new Buffer(1 << 12);
		int chunks;

		Found() {
			visible.clear();
		}
	}

	Gpu(Grid grid, TerrainPasses passes) {
		super(grid, Buffer.limit() / BOX_BYTES, GL45C.glCreateVertexArrays(), passes == null);
		int slots = grid.slots();
		boxes = Buffer.large((long) arena.capacity() * BOX_BYTES, (long) most * BOX_BYTES);
		last = new Found();
		next = new Found();
		pack = passes == null ? null : new PackPainter(passes);
		marks = pack == null ? null : Buffer.large(4L * arena.capacity(), 4L * most);
		String[] loose = pack == null ? new String[0] : new String[]{"LOOSE"};
		cullOpaque = Program.compute("cull", with("OPAQUE", loose));
		cullBlended = Program.compute("cull", with("BLENDED", loose));
		// Minecraft asks for OpenGL 3.2 and gets exactly that number, whatever the driver can do
		counted = GL.getCapabilities().GL_ARB_indirect_parameters;
		cullShadow = pack == null ? null : Program.compute("cull", "SHADOW", counted ? "COUNTED" : "UNCOUNTED");
		pick = Program.compute("pick", loose);
		for (int layer = 0; layer < Layer.OPAQUE && pack == null; layer++) {
			opaque[layer] = terrain("LISTED", pairs(layer), ALPHA_TEST[layer]);
			changedOpaque[layer] = terrain("LISTED", "CHANGED", pairs(layer), ALPHA_TEST[layer]);
		}
		draws = pack == null ? new Ring(1 << 18) : null;
		stopwatch = pack == null ? new Stopwatch(trial::took) : null;
		sections = new Buffer((long) slots * SECTION_BYTES);
		reachOf = new int[slots];
		GL45C.glEnableVertexArrayAttrib(vertexArray, 0);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 0, 4, GL11C.GL_UNSIGNED_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 0, 0);
		GL45C.glEnableVertexArrayAttrib(vertexArray, 1);
		GL45C.glVertexArrayAttribIFormat(vertexArray, 1, 3, GL11C.GL_INT, 0);
		GL45C.glVertexArrayAttribBinding(vertexArray, 1, 1);
		GL45C.glVertexArrayBindingDivisor(vertexArray, 1, 1);
		GL45C.glVertexArrayVertexBuffer(vertexArray, 1, sections.id(), 0, SECTION_BYTES);
		index(Listing.CHUNK);
	}

	@Override
	void connect() {
		GL45C.glVertexArrayVertexBuffer(vertexArray, 0, corners.buffer.id(), 0, 4 * Quads.CORNER_INTS);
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
			supportsPacks = !Abilities.OLD && GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 6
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
		for (var found : new Found[]{last, next}) {
			long before = found.visible.size();
			if (found.visible.ensure(capacity / Quads.BLOCK * 4, true)) {
				found.visible.clear(before, found.visible.size() - before);
			}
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

	@Override
	void choose(Reach.Result reach, byte[] content, Section[] all) {
		int[] before = listed;
		super.choose(reach, content, all);
		// What left the reach must not be drawn once more
		reaches++;
		for (int slot : listed) {
			reachOf[slot] = reaches;
		}
		for (int slot : before) {
			if (reachOf[slot] != reaches && all[slot].total > 0) {
				forget(all[slot]);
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
		magnitude = Lens.magnitude(view, projection);
		this.projection = projection;
		depthOf = Lens.depthOf(projection);
		// The pyramid and what the last tested frame found belong to Minecraft's main target. What packs move changes from frame to frame.
		boolean isMain = Target.isMain();
		boolean same = sameView && !changed && pack == null && isMain;
		repeated = same && tested;
		if (repeated) {
			drawKnown(last, false, 0, AT_ONCE, view, projection, camera);
			leftovers = true;
			release();
			return;
		}
		if (pack == null) {
			direct = !isMain || !same && trial.second();
			if (!same && isMain) {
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
		int[] empty = listing.renew();
		if (empty != null) {
			work.ensure(8L * listing.blocks, false);
			emptyFrame.ensure(4L * empty.length, false);
			emptyFrame.write(empty);
		}
		next.chunks = listing.chunks;
		next.list.ensure(4L * listing.length(), false);
		long bytes = Listing.offset(Layer.OPAQUE, listing.chunks);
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
			drawCounts[layer] = sight(layer).write(layer, draws.address(at));
			at += drawCounts[layer] * COMMAND_BYTES;
		}
	}

	@Override
	void drawRuns(int layer) {
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, draws.id());
		drawLayer(layer, drawsOf[layer], drawCounts[layer]);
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
		next.list.bindStorage(3);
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
			blocks.bindStorage(1);
			found.list.bindStorage(2);
			found.visible.bindStorage(3);
			bindVertexArray(listArray);
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawLayer(layer, Listing.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
			types[layer].clearRenderState();
		}
	}

	private void drawPacked(Found found, boolean removed, int firstDraw, int draws, Matrix4f view, Matrix4f projection, Vec3 camera) {
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			var program = pack.begin(layer, step, view, projection, camera);
			if (program != null && draws > 0) {
				program.set("damascium_Changed", removed ? 1 : 0);
				bindPacked(program);
				found.list.bindStorage(TerrainPasses.FIRST_STORAGE + 3);
				found.visible.bindStorage(TerrainPasses.FIRST_STORAGE + 4);
				found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
				drawLayer(layer, Listing.offset(layer, found.chunks) + (long) firstDraw * COMMAND_BYTES, draws);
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
		int count = layer == Layer.TRANSLUCENT ? translucentCount : opaqueCount;
		var program = count == 0 ? null : pack.begin(layer, PackPainter.Step.BOTH, view, projection, camera);
		if (program != null) {
			bindPacked(program);
			shadowCommands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			for (int list = layer == Layer.SOLID ? 0 : layer + 1; list <= layer + 1; list++) {
				long offset = (long) list * opaqueCount * COMMAND_BYTES;
				if (counted) {
					shadowLengths.bind(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB);
					ARBIndirectParameters.glMultiDrawElementsIndirectCountARB(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, (long) Listing.COUNTER_BYTES * list, count, COMMAND_BYTES);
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

	@Override
	Stream<Buffer> buffers() {
		return Stream.concat(super.buffers(), Stream.of(boxes, sections, marks, shadowCommands, shadowLengths, opaqueOrder, translucentOrder, work, emptyFrame, blendedCommands, last.visible,
			last.list, last.frame, next.visible, next.list, next.frame).filter(Objects::nonNull));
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
