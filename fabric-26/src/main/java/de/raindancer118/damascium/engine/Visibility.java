package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import de.raindancer118.damascium.vulkan.ComputeShader;
import de.raindancer118.damascium.vulkan.ComputeShader.Slot;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds out on the graphics card which quads can be seen. A frame first draws what the last one found, tests everything against its depth
 * and then draws what is new. While neither the view nor the world changes, what was found is all there is to draw. See docs/PROOF.md,
 * theorems 1 and 2, and lemma 22.
 */
final class Visibility implements AutoCloseable {
	private static final int SECTION_BYTES = 60;
	private static final int[] NOTHING = new int[SECTION_BYTES / Integer.BYTES];
	static final int BLOCK_BYTES = 16;
	private static final int GIVEN_BYTES = 320;
	private static final int FIRST_SECTIONS = 1 << 12;
	private static final int LEVELS = 6;
	/** The sides of the pyramid are whole numbers of these, so every level can halve them. */
	private static final int TILE = 1 << LEVELS - 1;
	/** A megabyte. */
	private static final int LEAST_LIST = 1 << 20;
	/** Bytes that come with every run of a kernel. */
	private static final int COUNTS = 8;
	/** Many graphics cards take 65535 groups beside each other at most. */
	private static final int ROW = 1 << 15;

	/** @param chunk quads per draw */
	record Kernels(ComputeDevice card, int chunk, ComputeShader shrink, ComputeShader shrinkFurther, ComputeShader cullOpaque,
			ComputeShader cullTranslucent, ComputeShader pick,
			ComputeShader tally) {
		/**
		 * @param row groups of work beside each other, see frame.glsl.
		 * @param chunk quads per draw, at least those of a block
		 */
		static Kernels compile(ComputeDevice card, int row, int chunk) {
			var all = new Preparation(card, row, chunk);
			Kernels done = null;
			while (done == null) {
				done = all.advance();
			}
			return done;
		}
	}

	/** The two of the {@link Kernels} that care about it, for terrain that the wind moves. */
	private record LooseKernels(ComputeDevice card, ComputeShader cullOpaque, ComputeShader pick) {
		private static LooseKernels compile(ComputeDevice card, int chunk) {
			var given = given(ROW, chunk, "LOOSE");
			return new LooseKernels(card, Visibility.cullOpaque(card, given), Visibility.pick(card, given));
		}
	}

	private static String given(int row, int chunk, String... more) {
		var defines = Stream.concat(Stream.of("BLENDS " + (Layer.COUNT - Layer.OPAQUE), "ROW " + row + "u", "CHUNK " + chunk + "u"),
				Stream.of(more)).toArray(String[]::new);
		return ShaderTexts.whole("given.glsl", defines);
	}

	private static ComputeShader cullOpaque(ComputeDevice card, String given) {
		return card.kernel("cull", given + ShaderTexts.whole("cull.csh", "OPAQUE"), COUNTS, Slot.STORAGE, Slot.STORAGE, Slot.NONE,
				Slot.NONE, Slot.STORAGE, Slot.STORAGE, Slot.NONE, Slot.UNIFORM, Slot.STORAGE);
	}

	private static ComputeShader pick(ComputeDevice card, String given) {
		var some = Slot.STORAGE;
		return card.kernel("pick", given + ShaderTexts.whole("pick.csh", "SHAPED"), COUNTS, some, some, some, some, some, some, some,
				Slot.UNIFORM, some, some);
	}

	/** Compiles {@link Kernels} one after the other, so that the time for it can be spread over some pictures. */
	private static final class Preparation {
		private final ComputeDevice card;
		private final int chunk;
		private final Iterator<Supplier<ComputeShader>> steps;
		private final List<ComputeShader> done = new ArrayList<>();

		private Preparation(ComputeDevice card, int row, int chunk) {
			this.card = card;
			this.chunk = chunk;
			var none = Slot.NONE;
			var some = Slot.STORAGE;
			var given = given(row, chunk);
			var pyramid = ShaderTexts.whole("pyramid.csh");
			// In the order of the record
			steps = List.<Supplier<ComputeShader>>of(
					() -> card.kernel("shrink", ShaderTexts.whole("shrink.glsl") + pyramid, 16, Slot.PICTURE, some),
					() -> card.kernel("shrink further", ShaderTexts.whole("shrink.glsl", "CONTINUED") + pyramid, 16, none, some),
					() -> cullOpaque(card, given),
					() -> card.kernel("cull translucent", given + ShaderTexts.whole("cull.csh", "BLENDED"), COUNTS, some, some, none, some,
							some, none, none, Slot.UNIFORM, some),
					() -> pick(card, given),
					() -> card.kernel("tally", given + ShaderTexts.whole("tally.csh"), COUNTS, none, none, none, none, some, none, none,
							Slot.UNIFORM, some))
					.iterator();
		}

		/** @return null while there are more to come */
		Kernels advance() {
			done.add(steps.next().get());
			return steps.hasNext() ? null
					: new Kernels(card, chunk, done.get(0), done.get(1), done.get(2), done.get(3), done.get(4), done.get(5));
		}
	}

	/** They stay for good, so another world or view distance does not wait for the driver to compile them again. */
	static Kernels kernels;
	/** Null until the wind moves something. */
	private static LooseKernels loose;
	/** Null unless some of the kernels are compiled and others are not. */
	private static Preparation preparation;

	/** What one frame finds and the next one starts with. They take turns. */
	private static final class Found {
		/** Which part of the {@link QuadMemory} has the bits. */
		final int bits;
		/** The draws, see frame.glsl. */
		GpuBuffer frame;
		int chunks;
		ComputeShader.Bound cullOpaque;
		ComputeShader.Bound cullTranslucent;
		ComputeShader.Bound pick;
		ComputeShader.Bound tally;

		Found(int bits) {
			this.bits = bits;
		}
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");

	private final ComputeDevice card;
	private final Uploads uploads;
	private final QuadMemory memory;
	private final ShapeMemory shapes;
	private final Kernels run;
	private final QuadLists listing;
	/** What every frame starts with. */
	private ByteBuffer empty = MemoryUtil.memAlloc(0);
	/** See given.glsl. */
	private final ByteBuffer given = MemoryUtil.memCalloc(GIVEN_BYTES);
	private final GpuBuffer view;
	/** What cull.csh knows about each section, by its id. */
	private GpuBuffer descriptions;
	private GpuBuffer order;
	private GpuBuffer translucentOrder;
	private GpuBuffer translucentCommands;
	/** What cull hands on to pick. */
	private GpuBuffer entries;
	private GpuBuffer pyramid;
	/** The quads that the last frame found. The next one writes over it once they are drawn, see docs/PROOF.md, lemma 31. */
	private GpuBuffer list;
	private Found last = new Found(QuadMemory.BITS);
	private Found next = new Found(QuadMemory.BITS + 1);
	/** Blocks of quads that went, while the last list may still have them. */
	private final BitSet gone = new BitSet();
	/** The last list has some that lost their bit. */
	private boolean isAnyGone;
	private ComputeShader.Bound shrink;
	private ComputeShader.Bound shrinkFurther;
	/** Whether the wind moves what is tested. */
	private boolean isLoose;
	private GpuTextureView depth;
	/** The ones that pick reads now. */
	private GpuBuffer boxes;
	/** The lists of sections, if the graphics card does not have them yet. */
	private int[] opaque = {};
	private int[] translucent = {};
	private int opaqueCount;
	private int translucentCount;

	/**
	 * Compiles one kernel, if there are any to compile.
	 *
	 * @return whether there are more
	 */
	static boolean prepare(ComputeDevice card) {
		if (kernels != null && kernels.card == card) {
			return false;
		}
		var current = preparation == null || preparation.card != card ? new Preparation(card, ROW, QuadLists.CHUNK) : preparation;
		// If it fails, whoever tries again begins anew
		preparation = null;
		kernels = current.advance();
		preparation = kernels == null ? current : null;
		return kernels == null;
	}

	/** @return whether the card and its driver can do it. Compiles what is left to compile */
	static boolean isPossible(ComputeDevice card) {
		if (card == null) {
			return false;
		}
		try {
			boolean isMore = true;
			while (isMore) {
				isMore = prepare(card);
			}
			return true;
		} catch (RuntimeException failure) {
			LOGGER.error("Cannot find out what is hidden, so everything in view gets drawn", failure);
			return false;
		}
	}

	/** Only if {@link #isPossible}. */
	Visibility(ComputeDevice card, Uploads uploads, QuadMemory memory, ShapeMemory shapes) {
		this.card = card;
		this.uploads = uploads;
		this.memory = memory;
		this.shapes = shapes;
		run = kernels;
		listing = new QuadLists(run.chunk);
		view = card.memory("Damascium view", GIVEN_BYTES, GpuBuffer.USAGE_UNIFORM);
		try {
			descriptions = descriptions(FIRST_SECTIONS);
		} catch (RuntimeException failure) {
			close();
			throw failure;
		}
	}

	private GpuBuffer descriptions(long sections) {
		return card.memory("Damascium descriptions", sections * SECTION_BYTES, GpuBuffer.USAGE_COPY_SRC);
	}

	/** The most quads this card can test. */
	static long most(ComputeDevice card) {
		return card.largestStorage() / QuadShapes.HEAD_BYTES;
	}

	/** The memory has room for more quads now. */
	void grown() {
		if (!memory.isPaged()) {
			unbind();
		}
	}

	void store(Section section, Mesh mesh) {
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			section.layers[group / Quads.SIDES] += mesh.counts[group];
		}
		listing.account(section.layers, 1);
		// Shader packs look up the place of the others as well
		int placed = memory.isMarked() ? section.total : section.opaque;
		if (placed > 0) {
			int used = Quads.whole(placed) / Quads.BLOCK;
			int[] places = new int[used * BLOCK_BYTES / Integer.BYTES];
			for (int at = 0; at < places.length;) {
				places[at++] = section.x << 4;
				places[at++] = section.y << 4;
				places[at++] = section.z << 4;
				places[at++] = section.since;
			}
			uploads.add(places, 0, places.length, blocks(), (long) section.base / Quads.BLOCK * BLOCK_BYTES);
		}
	}

	void describe(Section section, Mesh mesh) {
		long offset = (long) section.id * SECTION_BYTES;
		if (offset >= descriptions.size()) {
			growDescriptions();
		}
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.calloc(SECTION_BYTES);
			data.putInt(section.x << 4).putInt(section.y << 4).putInt(section.z << 4).putInt(mesh.low).putInt(mesh.high)
					.putInt(section.base);
			for (int count : mesh.counts) {
				data.putShort((short) count);
			}
			data.putInt(SECTION_BYTES - 4, mesh.leaks);
			uploads.add(data.clear(), descriptions, offset);
		}
	}

	private void growDescriptions() {
		uploads.flush();
		var larger = descriptions(2 * descriptions.size() / SECTION_BYTES);
		var work = card.work();
		work.copy(descriptions, 0, larger, 0, descriptions.size());
		work.finish();
		descriptions.close();
		descriptions = larger;
		unbind();
	}

	/** Undoes {@link #describe}. */
	void forget(int id) {
		uploads.add(NOTHING, 0, NOTHING.length, descriptions, (long) id * SECTION_BYTES);
	}

	void free(Section section) {
		unlist(section);
		listing.account(section.layers, -1);
		Arrays.fill(section.layers, 0);
	}

	/** Takes the quads of a section out of what the last frame found. */
	void unlist(Section section) {
		if (section.opaque > 0) {
			gone.set(section.base / Quads.BLOCK, (section.base + Quads.whole(section.opaque)) / Quads.BLOCK);
		}
	}

	/**
	 * @param opaque near first
	 * @param translucent far first
	 */
	void list(int[] opaque, int[] translucent) {
		this.opaque = opaque;
		this.translucent = translucent;
		translucentCount = translucent.length;
	}

	private GpuBuffer ensure(GpuBuffer buffer, String name, long bytes, int usage) {
		if (buffer != null && buffer.size() >= bytes) {
			return buffer;
		}
		if (buffer != null) {
			buffer.close();
		}
		unbind();
		return card.memory("Damascium " + name, Math.max(1 << 12, (bytes + bytes / 2 + 15) / 16 * 16), usage);
	}

	/** @param most quads per opaque layer that the next frame can find, see {@link QuadTiles} */
	void expect(int[] most) {
		listing.expect(most, System.nanoTime());
	}

	/**
	 * Before a frame that will be tested, while no render pass is open.
	 *
	 * @param opaqueCount how many of the first opaque sections are enough
	 * @param wind null while nothing moves
	 * @param shift how many blocks a shader pack may shift the picture for each block of distance
	 * @param depthOf what {@link CameraPrecision#depthOf} says about depths that grow with the distance
	 */
	void prepare(int opaqueCount, ViewFrustum frustum, float[] depthOf, SectionsInView.Movement wind, float shift) {
		this.opaqueCount = opaqueCount;
		allow(wind);
		given.putFloat(304, shift);
		uploadLists();
		makeRoom(frustum.width, frustum.height);
		clearGone();
		describeView(frustum, depthOf);
	}

	/** What the wind moves may be a bit beside its place, and turned. */
	private void allow(SectionsInView.Movement wind) {
		if (isLoose != (wind != null)) {
			isLoose = wind != null;
			unbind();
		}
		if (isLoose && (loose == null || loose.card != card)) {
			loose = LooseKernels.compile(card, run.chunk);
		}
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			given.putFloat(272 + 4 * layer, isLoose ? wind.reach(layer) : 0).putFloat(288 + 4 * layer, isLoose ? wind.tilt(layer) : 0);
		}
		given.putFloat(284, isLoose ? wind.reach(Layer.TRANSLUCENT) : 0);
		given.putFloat(300, isLoose ? wind.turnsWithin() : 0);
	}

	private void uploadLists() {
		if (opaque == null) {
			return;
		}
		order = ensure(order, "order", 4L * opaque.length, 0);
		uploads.add(opaque, 0, opaque.length, order, 0);
		translucentOrder = ensure(translucentOrder, "translucent order", 4L * translucent.length, 0);
		uploads.add(translucent, 0, translucent.length, translucentOrder, 0);
		translucentCommands = ensure(translucentCommands, "translucent commands",
				(long) (Layer.COUNT - Layer.OPAQUE) * translucent.length * QuadLists.COMMAND_BYTES, Game.USAGE_DRAWS);
		opaque = null;
		translucent = null;
	}

	/** For what the next test finds. */
	private void makeRoom(int width, int height) {
		int[] start = listing.renew();
		if (start != null) {
			empty = MemoryUtil.memRealloc(empty, 4 * start.length).clear();
			empty.asIntBuffer().put(start);
			entries = ensure(entries, "entries", 8L * listing.blocks, 0);
		}
		next.chunks = listing.chunks;
		next.frame = ensure(next.frame, "frame", empty.capacity(), Game.USAGE_DRAWS | GpuBuffer.USAGE_COPY_SRC);
		pyramid = ensure(pyramid, "pyramid", 4L * pyramidSide(width) * pyramidSide(height) / 3 * 4, 0);
	}

	/** What is in it was drawn already. An eighth stays free, so that it does not swing. */
	private void makeRoomForList() {
		long needed = 4L * listing.length();
		if (list == null || list.size() < needed || list.size() > Math.max(LEAST_LIST, needed + needed / 4)) {
			if (list != null) {
				list.close();
			}
			unbind();
			list = card.memory("Damascium list", Math.max(LEAST_LIST, needed + needed / 8) / 4 * 4, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER);
		}
	}

	private static int pyramidSide(int pixels) {
		return (pixels + 8 * TILE - 1) / (8 * TILE) * TILE;
	}

	/** Fills in what given.glsl asks for. */
	private void describeView(ViewFrustum frustum, float[] depthOf) {
		frustum.matrix.get(0, given);
		var magnitude = CameraPrecision.magnitude(frustum.view, frustum.projection);
		for (int i = 0; i < 4; i++) {
			given.putFloat(64 + 4 * i, magnitude[i]).putInt(176 + 4 * i, listing.starts[i]);
		}
		for (int i = 0; i < 6; i++) {
			frustum.planes[i].get(80 + 16 * i, given);
		}
		var camera = frustum.camera;
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		frustum.eye.get(192, given).putFloat(204, 1F / (1 << card.subpixelBits()));
		given.putFloat(208, (float) (camera.x - x)).putFloat(212, (float) (camera.y - y)).putFloat(216, (float) (camera.z - z));
		given.putInt(220, listing.chunks);
		given.putInt(224, x).putInt(228, y).putInt(232, z).putInt(236, LEVELS);
		given.putFloat(240, depthOf[0]).putFloat(244, depthOf[1]).putFloat(248, frustum.width).putFloat(252, frustum.height);
		given.putInt(256, pyramidSide(frustum.width)).putInt(260, pyramidSide(frustum.height));
	}

	private void clearGone() {
		if (!gone.isEmpty()) {
			isAnyGone = true;
			var work = card.work();
			for (int from = gone.nextSetBit(0); from >= 0;) {
				int to = gone.nextClearBit(from);
				work.fill(memory.get(last.bits), 4L * from, 4L * (to - from), 0);
				from = gone.nextSetBit(to);
			}
			work.finish();
			gone.clear();
		}
	}

	/** Which quads can be seen, now that those of the last frame are drawn? Between two render passes. */
	void test(GpuTextureView depth) {
		makeRoomForList();
		bind(depth);
		int width = (int) given.getFloat(248);
		int height = (int) given.getFloat(252);
		int pyramidWidth = given.getInt(256);
		int pyramidHeight = given.getInt(260);
		var work = card.work();
		work.write(view, 0, given);
		work.write(next.frame, 0, empty);
		work.fill(memory.get(next.bits), 0, 4L * memory.capacity() / Quads.BLOCK, 0);
		// A texel of the first level covers 8x8 pixels, one of the third 32x32. Each step makes three levels
		work.run(shrink, (width + 31) / 32, (height + 31) / 32, 1, width, height, pyramidWidth, pyramidHeight);
		work.barrier();
		int thirdWidth = (width + 31) / 32;
		int thirdHeight = (height + 31) / 32;
		work.run(shrinkFurther, (thirdWidth + 7) / 8, (thirdHeight + 7) / 8, 1, thirdWidth, thirdHeight, pyramidWidth, pyramidHeight);
		work.barrier();
		if (opaqueCount > 0) {
			work.run(next.cullOpaque, (opaqueCount + 63) / 64, 1, 1, opaqueCount, listing.blocks);
		}
		if (translucentCount > 0) {
			work.run(next.cullTranslucent, (translucentCount + 63) / 64, 1, 1, translucentCount, translucentCount);
		}
		work.barrier();
		work.runAsTold(next.pick, next.frame, 0, 0, listing.blocks);
		work.barrier();
		work.run(next.tally, (2 * Layer.OPAQUE * listing.chunks + 31) / 32, 1, 1, 0, 0);
		work.finish();
		var found = next;
		next = last;
		last = found;
		isAnyGone = false;
	}

	private void bind(GpuTextureView depth) {
		if (this.depth != depth || boxes != shapes.boxes()) {
			unbind();
			this.depth = depth;
			boxes = shapes.boxes();
		}
		if (shrink == null) {
			shrink = run.shrink.with(depth, pyramid);
			shrinkFurther = run.shrinkFurther.with(null, pyramid);
		}
		if (next.pick == null) {
			next.cullOpaque = (isLoose ? loose.cullOpaque : run.cullOpaque).with(descriptions, order, null, null, next.frame, entries, null,
					view, pyramid);
			next.cullTranslucent = run.cullTranslucent.with(descriptions, translucentOrder, null, translucentCommands, next.frame, null,
					null, view, pyramid);
			next.pick = (isLoose ? loose.pick : run.pick).with(blocks(), entries, memory.get(next.bits), list, next.frame,
					memory.get(QuadMemory.HEADS),
					memory.get(last.bits), view, pyramid, boxes);
			next.tally = run.tally.with(null, null, null, null, next.frame, null, null, view, pyramid);
		}
	}

	/** One of the buffers was replaced. */
	private void unbind() {
		Stream.of(shrink, shrinkFurther, last.cullOpaque, last.cullTranslucent, last.pick, last.tally, next.cullOpaque,
				next.cullTranslucent, next.pick, next.tally).filter(Objects::nonNull).forEach(ComputeShader.Bound::close);
		shrink = null;
		shrinkFurther = null;
		for (var found : new Found[] {last, next}) {
			found.cullOpaque = null;
			found.cullTranslucent = null;
			found.pick = null;
			found.tally = null;
		}
	}

	/** Whether some of the last list have to be skipped. */
	boolean isAnyGone() {
		return isAnyGone;
	}

	GpuBuffer blocks() {
		return memory.get(QuadMemory.PLACES);
	}

	GpuBuffer list() {
		return list;
	}

	GpuBuffer visible() {
		return memory.get(last.bits);
	}

	/** What the graphics card counted while it looked, see frame.glsl. */
	GpuBuffer counts() {
		return last.frame;
	}

	/**
	 * @param all or only what was not drawn before the test.
	 * @return null if there is nothing
	 */
	GpuBufferSlice draws(int layer, boolean all) {
		if (last.chunks == 0) {
			return null;
		}
		long half = (long) last.chunks * QuadLists.COMMAND_BYTES;
		long start = QuadLists.offset(layer, last.chunks);
		return all ? last.frame.slice(start, 2 * half) : last.frame.slice(start + half, half);
	}

	/** One draw per section, far first. Those that are hidden draw nothing. */
	GpuBufferSlice translucentDraws(int layer) {
		long length = (long) translucentCount * QuadLists.COMMAND_BYTES;
		return translucentCount == 0 ? null : translucentCommands.slice((layer - Layer.OPAQUE) * length, length);
	}

	private Stream<GpuBuffer> buffers() {
		return Stream.of(view, descriptions, order, translucentOrder, translucentCommands, entries, pyramid, list, last.frame, next.frame)
				.filter(Objects::nonNull);
	}

	/** Without the {@link QuadMemory}. */
	long bytes() {
		return buffers().mapToLong(GpuBuffer::size).sum();
	}

	@Override
	public void close() {
		unbind();
		buffers().forEach(GpuBuffer::close);
		MemoryUtil.memFree(empty);
		MemoryUtil.memFree(given);
	}
}
