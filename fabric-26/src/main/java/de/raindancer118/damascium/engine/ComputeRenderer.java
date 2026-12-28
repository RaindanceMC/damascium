package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Everything that lives on the graphics card: the geometry of all sections, and the draws of a frame. Those for everything in view come
 * from the processor. {@link Visibility} lets the graphics card find out what is hidden, where that is worth it.
 */
final class ComputeRenderer implements AutoCloseable {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** Where a section is and when it appeared, see terrain.vsh. */
	private static final int SECTION_INTS = 4;
	private static final int SECTION_BYTES = 4 * SECTION_INTS;
	private static final int FIRST_SECTIONS = 1 << 12;
	/** After that the list of a view gets no shorter. See docs/PROOF.md, theorem 2. */
	private static final int ENOUGH_TESTS = 2;
	private static final int FRAME_BYTES = 32;
	/** The draws come behind the values of the frame. */
	private static final int DRAWS_START = 64;
	private static final int FRAME_USAGE = Game.USAGE_DRAWS | GpuBuffer.USAGE_UNIFORM;
	/** Half a gigabyte of them. */
	private static final int MOST_QUADS = Integer.getInteger("damascium.mostQuads", 1 << 25);
	/** What {@link ViewReach} may take per slot, about seven times what it does once Java has translated it. */
	private static final long REACH_NANOS_PER_SLOT = 25;
	/** Quads per slot in the last world. The next one starts with as much memory, growing step by step holds up the chunks. */
	private static float lastDensity;

	private final GpuDevice device = RenderSystem.getDevice();
	/** Null if it can only draw. */
	private final ComputeDevice card;
	private final Uploads uploads = new Uploads(device, ComputeDevice.of(device));
	private final int slots;

	// The geometry

	/** How many quads there can be. */
	private final int capacityLimit;
	private final Arena arena;
	final QuadMemory memory;
	/** What the quads consist of. */
	final QuadShapes shapes;
	private final ShapeMemory shapeMemory;
	/** The most quads one draw can have. */
	private int longest;
	final SectionIds ids = new SectionIds();
	final DrawTable drawTable = new DrawTable();
	/** Four numbers per section by its id, once as the graphics card has them and once as it should. */
	GpuBuffer sections;
	private int[] places = new int[FIRST_SECTIONS * SECTION_INTS];
	/** Ids whose places changed since the last {@link #flush}. */
	private final BitSet moved = new BitSet();

	// What may be drawn: the sections in reach of the eye, by their ids

	Reachable reach;
	int[] opaque = {};
	int[] translucent = {};
	/** The first ones of {@link #opaque} are enough while the eye stays in its section, and these of the others. */
	private int nearCount;
	private int[] nearTranslucent = {};
	/** By id the number of the last list that had it. */
	private int[] lastListOf = {};
	private int lists;

	// The frame at hand

	ViewFrustum frustum = new ViewFrustum(new Matrix4f(), new Matrix4f(), Vec3.ZERO, 0, 0);
	/** The view is the one of the last frame. */
	private boolean isSameView;
	/** The eye is still in the section that the search began in. */
	private boolean isNear;
	/** Something came or went since the last frame. */
	private boolean isChanged = true;
	/** The graphics card had no memory left for something. Until there is another engine, nothing is drawn. */
	private boolean isOut;

	// Draws for everything in view

	private final QuadTiles tiles = new QuadTiles(drawTable);
	private final SectionsInView opaqueInView = new SectionsInView(drawTable);
	private final SectionsInView translucentInView = new SectionsInView(drawTable);
	/** Null to go without. */
	private final ViewReach viewReach;
	private final Backoff viewReachPause;
	private final FrameMemory frames = new FrameMemory("Damascium draws", FRAME_USAGE);

	// Draws for what is visible

	/** Null if the card cannot tell what is hidden. */
	final Visibility visibility;
	/**
	 * So often in a row the graphics card found out what is visible in the last view. From the first time on it knows all of that, but what
	 * was hidden only by something new is left out from the second time on.
	 */
	private int tests;
	/** Decides between showing everything in view and finding out first what is hidden. */
	Trial trial = new Trial();
	/** Null if there is nothing to decide or no clock. */
	private final GpuStopwatch stopwatch;
	/** The same for a pack, which draws past Minecraft. */
	private final PackStopwatch packStopwatch;
	/** Whether that one runs in this picture. */
	private boolean isPackTimed;

	/** @param isMarked whether a shader pack wants to know what each quad belongs to */
	ComputeRenderer(Grid grid, QuadShapes shapes, boolean isMarked) {
		this(grid.slots(), MOST_QUADS, new ViewReach(grid), shapes, isMarked);
	}

	ComputeRenderer(int slots, int allowed, ViewReach viewReach, QuadShapes shapes) {
		this(slots, allowed, viewReach, shapes, false);
	}

	/**
	 * @param allowed how many quads there may be, if the graphics card takes that many
	 * @param viewReach null to go without
	 * @param shapes what the meshes are packed with
	 */
	private ComputeRenderer(int slots, int allowed, ViewReach viewReach, QuadShapes shapes, boolean isMarked) {
		this.slots = slots;
		this.shapes = shapes;
		this.viewReach = viewReach;
		viewReachPause = new Backoff(REACH_NANOS_PER_SLOT * slots);
		card = isMarked ? ComputeDevice.forPacks(device) : ComputeDevice.of(device);
		capacityLimit = capacityLimit(allowed);
		boolean isTested = Visibility.isPossible(card);
		memory = QuadMemory.of(device, card, isTested, isMarked, lastDensity, slots, capacityLimit);
		arena = new Arena(memory.capacity());
		var made = new ArrayList<Runnable>();
		try {
			sections = createSections(FIRST_SECTIONS);
			made.add(sections::close);
			shapeMemory = new ShapeMemory(device, isTested ? card : null, uploads);
			made.add(shapeMemory::close);
			visibility = isTested ? new Visibility(card, uploads, memory, shapeMemory) : null;
		} catch (RuntimeException failure) {
			made.forEach(Runnable::run);
			memory.leave();
			throw failure;
		}
		stopwatch = visibility == null || isMarked ? null : GpuStopwatch.create(device, (second, nanos) -> trial.took(second, nanos));
		packStopwatch = visibility != null && isMarked ? new PackStopwatch((second, nanos) -> trial.took(second, nanos)) : null;
	}

	private int capacityLimit(int allowed) {
		long most = Math.min(allowed, Math.min(Version.texels(device), Game.largestBuffer(device) / QuadShapes.REST_BYTES));
		return (int) (card == null ? most : Math.min(most, Visibility.most(card))) / Quads.BLOCK * Quads.BLOCK;
	}

	private GpuBuffer createSections(int count) {
		return ComputeDevice.buffer(device, "Damascium sections", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
				(long) count * SECTION_BYTES);
	}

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
		section.base = start;
		int heads = mesh.total * QuadShapes.HEAD_BYTES;
		uploads.add(mesh.quads.slice(0, heads), memory.get(QuadMemory.HEADS), (long) start * QuadShapes.HEAD_BYTES);
		uploads.add(mesh.quads.slice(heads, mesh.total * QuadShapes.REST_BYTES), memory.get(QuadMemory.QUADS),
				(long) start * QuadShapes.REST_BYTES);
		if (mesh.marks != null) {
			uploads.add(mesh.marks, memory.get(QuadMemory.MARKS), (long) start * Integer.BYTES);
		}
		longest = Math.max(longest, mesh.total);
		if (visibility != null) {
			visibility.store(section, mesh);
		}
		return true;
	}

	/** @return -1 if there is no room left */
	private int growAndTake(int count) {
		int larger = Arena.grown(arena.capacity(), count, memory.isPaged(), capacityLimit);
		if (arena.capacity() == capacityLimit || !hasRoom(memory.added(larger))) {
			return -1;
		}
		uploads.flush();
		boolean isLarger = memory.grow(larger);
		if (visibility != null) {
			visibility.grown();
		}
		if (!isLarger) {
			return -1;
		}
		arena.grow(larger);
		return arena.take(count);
	}

	/** @param added bytes on top of those that the graphics card has */
	private boolean hasRoom(long added) {
		var memory = card == null ? null : card.memory();
		return memory == null ? VideoMemory.hasRoom(bytes() + added)
				: VideoMemory.hasRoom(bytes() + added, memory.all(), memory.free() - added);
	}

	/** Everything is built. Gives back the memory that turned out not to be needed. */
	void becameIdle() {
		if (memory.isPaged()) {
			arena.shrink(arena.enough());
			memory.shrink(arena.capacity());
		}
	}

	/** What was stored for the section gets drawn from the next list on, or from now on if the last one names it already. */
	void show(Section section, Mesh mesh) {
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
	private void describe(Section section, Mesh mesh) {
		drawTable.describe(section.id, section.slot, section.x << 4, section.y << 4, section.z << 4, mesh.low, mesh.high, section.base,
				mesh.counts, mesh.leaks);
		if (visibility != null) {
			tiles.add(section.id);
			visibility.describe(section, mesh);
		}
		int at = section.id * SECTION_INTS;
		if (at >= places.length) {
			places = Arrays.copyOf(places, 2 * places.length);
		}
		places[at] = section.x << 4;
		places[at + 1] = section.y << 4;
		places[at + 2] = section.z << 4;
		places[at + 3] = section.since;
		moved.set(section.id);
	}

	/** The section has nothing to draw any more. The list may name it for some more frames. */
	void removed(Section section) {
		if (section.id >= 0) {
			if (visibility != null) {
				visibility.forget(section.id);
			}
			ids.release(section);
		}
	}

	/** Gives back the memory of a section. */
	void free(Section section) {
		isChanged |= isInView(section);
		if (visibility != null) {
			tiles.remove(section.id);
			visibility.free(section);
		}
		drawTable.forget(section.id);
		arena.give(section.base, Quads.whole(section.total));
	}

	/**
	 * Puts the quads of a translucent layer into another order.
	 * @param packed by {@link QuadShapes}
	 * @param marks one for each of them, or null
	 */
	void replace(int start, int[] packed, int[] marks) {
		int count = packed.length / QuadShapes.INTS;
		uploads.add(packed, 0, count, memory.get(QuadMemory.HEADS), (long) start * QuadShapes.HEAD_BYTES);
		uploads.add(packed, count, packed.length - count, memory.get(QuadMemory.QUADS), (long) start * QuadShapes.REST_BYTES);
		if (marks != null) {
			uploads.add(marks, 0, count, memory.get(QuadMemory.MARKS), (long) start * Integer.BYTES);
		}
	}

	/** Sends everything stored since the last time. Has to happen before the frame is submitted. */
	void flush() {
		if (sections.size() < (long) places.length * Integer.BYTES) {
			sections.close();
			sections = createSections(places.length / SECTION_INTS);
			moved.set(0, ids.limit());
		}
		for (int from = moved.nextSetBit(0); from >= 0;) {
			int to = moved.nextClearBit(from);
			uploads.add(places, from * SECTION_INTS, (to - from) * SECTION_INTS, sections, (long) from * SECTION_BYTES);
			from = moved.nextSetBit(to);
		}
		moved.clear();
		shapeMemory.follow(shapes);
		uploads.flush();
	}

	/** Whether the graphics card refused something, see {@link #refused}. */
	boolean isOut() {
		return isOut;
	}

	/** @param failure what came instead of memory. Thrown again if it is about anything else */
	void refused(RuntimeException failure) {
		ComputeDevice.requireFull(failure);
		LOG.warn("The graphics card has no memory left: {}", failure.getMessage());
		isOut = true;
		isPackTimed = false;
		uploads.forget();
	}

	/** Holes in textures moved, so other quads may be visible through them. */
	void texturesChanged() {
		isChanged = true;
	}

	/**
	 * A new search is done.
	 * @param content per slot what is in it, see {@link Grid#content}
	 */
	void list(Reachable reach, byte[] content, Section[] all) {
		int[] opaqueSlots = reach.opaque(content);
		int[] translucentSlots = reach.translucent(content);
		list(SectionIds.of(opaqueSlots, all), SectionIds.of(translucentSlots, all));
		this.reach = reach;
		nearCount = reach.countNear(opaqueSlots);
		nearTranslucent = SectionIds.of(reach.near(translucentSlots), all);
		ids.reuseReleased();
	}

	/**
	 * @param opaque near first
	 * @param translucent far first
	 */
	void list(int[] opaque, int[] translucent) {
		int[] before = this.opaque;
		reach = null;
		this.opaque = opaque;
		this.translucent = translucent;
		isChanged = true;
		if (visibility != null) {
			unlistMissing(before);
			visibility.list(opaque, translucent);
		}
	}

	/** What left the reach must not be drawn once more, only because the last frame found it. */
	private void unlistMissing(int[] before) {
		lists++;
		if (lastListOf.length < ids.limit()) {
			lastListOf = Arrays.copyOf(lastListOf, ids.limit() + ids.limit() / 2);
		}
		for (int id : opaque) {
			lastListOf[id] = lists;
		}
		for (int id : before) {
			var section = ids.get(id);
			if (lastListOf[id] != lists && section != null) {
				visibility.unlist(section);
			}
		}
	}

	/** Before {@link #prepare}. */
	void startFrame(ViewFrustum now) {
		isSameView = now.isLike(frustum);
		frustum = now;
		var camera = now.camera;
		isNear = reach != null && reach.isIn(camera.x + now.eye.x, camera.y + now.eye.y, camera.z + now.eye.z);
	}

	/** @return whether the section touches the last view, however far its faces reach out of it */
	boolean isInView(Section section) {
		return frustum.touches(section);
	}

	/**
	 * @param now in milliseconds, like {@link Section#since}
	 * @param fade how long new sections take to appear
	 */
	Terrain prepare(int now, int fade, int atlasWidth, int atlasHeight) {
		if (!isOut) {
			try {
				return prepareAll(now, fade, atlasWidth, atlasHeight);
			} catch (RuntimeException failure) {
				refused(failure);
			}
		}
		return new Terrain(Version.transform(frustum.view, atlasWidth, atlasHeight), 0, this, visibility, null, memory, sections,
				Terrain.Step.RUNS, new GpuBufferSlice[Layer.COUNT], frustum, isNear, null);
	}

	private Terrain prepareAll(int now, int fade, int atlasWidth, int atlasHeight) {
		// The sides of a panorama are drawn within one frame, and there is only one list to start with
		boolean isTestable = visibility != null && !frames.isUsed() && opaque.length + translucent.length > 0;
		var movement = PackSource.movement();
		boolean isSame = isSameView && !isChanged && movement == null;
		var step = isTestable ? step(isSame) : Terrain.Step.RUNS;
		if (!isSame || step == Terrain.Step.RUNS) {
			tests = 0;
		}
		boolean isTimed = isTestable && !isSame && (stopwatch != null || packStopwatch != null) && trial.wantsTime();
		var watch = isTimed ? stopwatch : null;
		isPackTimed = isTimed && packStopwatch != null;
		isChanged = false;
		// Packs count depth from near to far on every version
		int sign = Game.NEAR_IS_LARGE && !memory.isMarked() ? -1 : 1;
		float[] depthOf = CameraPrecision.depthOf(new Matrix4f(frustum.projection).scaleLocal(1, 1, sign));
		if (step == Terrain.Step.PLANNED) {
			float shift = PackSource.shiftPerBlock(frustum.projection, frustum.width, frustum.height);
			visibility.expect(tiles.most(frustum.planes, frustum.camera, frustum.eye, movement == null ? Mood.now() : movement, shift));
			visibility.prepare(isNear ? nearCount : opaque.length, frustum, depthOf, movement, shift);
		}
		flush();
		boolean isRuns = step == Terrain.Step.RUNS;
		var buffer = frames.next(isRuns ? DRAWS_START + findInView(frustum, isNear) * SectionsInView.COMMAND_BYTES : FRAME_BYTES);
		GpuBufferSlice[] draws = null;
		try (var mapped = Game.map(buffer)) {
			long start = MemoryUtil.memAddress(mapped.data());
			MemoryUtil.memPutFloat(start, frustum.eye.x);
			MemoryUtil.memPutFloat(start + 4, frustum.eye.y);
			MemoryUtil.memPutFloat(start + 8, frustum.eye.z);
			MemoryUtil.memPutInt(start + 12, now);
			MemoryUtil.memPutInt(start + 16, fade);
			MemoryUtil.memPutFloat(start + 24, sign * depthOf[0]);
			MemoryUtil.memPutFloat(start + 28, sign * depthOf[1]);
			if (isRuns) {
				draws = writeDraws(buffer, start, DRAWS_START);
			}
		}
		int indices = 6 * (visibility == null ? longest : Math.max(longest, QuadLists.CHUNK));
		Version.number(indices);
		var transform = Version.transform(frustum.view, atlasWidth, atlasHeight);
		return new Terrain(transform, indices, this, visibility, buffer.slice(0, FRAME_BYTES), memory, sections, step,
				draws, frustum,
				isNear,
				watch);
	}

	private Terrain.Step step(boolean isSame) {
		if (isSame) {
			return tests >= ENOUGH_TESTS ? Terrain.Step.SAME : Terrain.Step.PLANNED;
		}
		trial.look(frustum.view);
		return PackSource.mayHideMore() || trial.second() ? Terrain.Step.RUNS : Terrain.Step.PLANNED;
	}

	/** Before a pack draws the first opaque layer. */
	void startTime(boolean isEverything) {
		if (isPackTimed) {
			packStopwatch.start(isEverything);
		}
	}

	/** After the last one. */
	void stopTime() {
		if (isPackTimed) {
			packStopwatch.stop();
			isPackTimed = false;
		}
	}

	/** What the last frame found is drawn. Between two render passes. */
	void test(GpuTextureView depth) {
		if (isOut) {
			return;
		}
		try {
			visibility.test(depth);
			tests++;
		} catch (RuntimeException failure) {
			refused(failure);
		}
	}

	/** @return per layer the draws for everything in view, hidden or not, null if there are none. See docs/PROOF.md, lemma 14 */
	GpuBufferSlice[] listInView(ViewFrustum frustum, boolean isNear) {
		int most = findInView(frustum, isNear);
		try {
			var buffer = frames.another(Math.max(1, most) * SectionsInView.COMMAND_BYTES);
			try (var mapped = Game.map(buffer)) {
				return writeDraws(buffer, MemoryUtil.memAddress(mapped.data()), 0);
			}
		} catch (RuntimeException failure) {
			refused(failure);
			return new GpuBufferSlice[Layer.COUNT];
		}
	}

	/**
	 * Finds all sections in view, hidden or not.
	 * @return how many draws that may take at most, see {@link #writeDraws}
	 */
	private int findInView(ViewFrustum frustum, boolean isNear) {
		int[] near = isNear ? nearTranslucent : translucent;
		var movement = PackSource.movement() == null ? Mood.now() : PackSource.movement();
		opaqueInView.allow(movement);
		translucentInView.allow(movement);
		// What a pack puts elsewhere altogether may be seen where its section is not
		boolean isInPlace = Math.max(movement.reach(Layer.SOLID), movement.reach(Layer.CUTOUT)) <= 1;
		var narrowed = isInPlace && isNear && viewReach != null && viewReachPause.isOver() && narrow(frustum) ? viewReach : null;
		opaqueInView.find(opaque, isNear ? nearCount : opaque.length, frustum.planes, frustum.camera, frustum.eye, narrowed, 0);
		translucentInView.find(near, near.length, frustum.planes, frustum.camera, frustum.eye, narrowed, 0);
		int most = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			most += inView(layer).mostDraws(layer);
		}
		return most;
	}

	/** @return whether {@link #viewReach} knows what can be seen in this view */
	private boolean narrow(ViewFrustum frustum) {
		long start = System.nanoTime();
		boolean isKnown = viewReach.look(reach, frustum.planes, frustum.camera, frustum.eye);
		viewReachPause.took(System.nanoTime() - start);
		return isKnown;
	}

	private GpuBufferSlice[] writeDraws(GpuBuffer buffer, long start, int at) {
		var draws = new GpuBufferSlice[Layer.COUNT];
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			int length = inView(layer).write(layer, start + at) * SectionsInView.COMMAND_BYTES;
			draws[layer] = length == 0 ? null : buffer.slice(at, length);
			at += length;
		}
		return draws;
	}

	private SectionsInView inView(int layer) {
		return layer < Layer.OPAQUE ? opaqueInView : translucentInView;
	}

	/** Everything prepared so far was drawn and submitted. */
	void endFrame() {
		frames.endFrame();
	}

	/** What {@link #quads} are made of, for the shader. */
	GpuBuffer shapes() {
		return shapeMemory.buffer();
	}

	int quads() {
		return arena.used();
	}

	int capacityLimit() {
		return capacityLimit;
	}

	long bytes() {
		return memory.bytes() + shapeMemory.buffer().size() + sections.size() + frames.bytes()
				+ (visibility == null ? 0 : visibility.bytes());
	}

	int drawnSections() {
		return opaque.length;
	}

	/** Those that grow with the number of quads. */
	List<GpuBuffer> large() {
		return memory.buffers();
	}

	@Override
	public void close() {
		leave();
		QuadMemory.deleteLeft();
	}

	/** Instead of {@link #close}, if the next one comes right away. */
	void leave() {
		lastDensity = (float) arena.used() / slots;
		sections.close();
		shapeMemory.close();
		frames.close();
		memory.leave();
		if (visibility != null) {
			visibility.close();
		}
		if (stopwatch != null) {
			stopwatch.close();
		}
		if (packStopwatch != null) {
			packStopwatch.close();
		}
	}
}
