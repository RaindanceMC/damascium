package de.raindancer118.damascium.engine;

import java.util.stream.Stream;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

/**
 * Which quads the last picture has shown, and which this one does. Each picture starts with those of the last one. Then pick.csh tests the
 * others against their depth and lists what turns out to be visible, too.
 */
final class VisibleQuads {
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;

	/** What one picture found visible. */
	static final class Found {
		/** One bit per quad. */
		final Buffer visible;
		/** Counters and draws, see frame.glsl. */
		final Buffer frame = new Buffer(1 << 12);
		int chunks;

		private Found(long quads) {
			visible = new Buffer(quads / Quads.BLOCK * 4);
			visible.clear();
		}
	}

	final QuadLists listing = new QuadLists();
	/** Blocks of quads that go on from the first test of a picture to the second. */
	private final Buffer work = new Buffer(1 << 16);
	/** The visible quads of the last tested picture, until this one writes its own. */
	final Buffer list;
	/** What the last picture found, and what this one does. They take turns. */
	Found last;
	Found next;
	private final Buffer emptyFrame = new Buffer(1 << 12);
	private Program pick;
	private final Program tally = tallyProgram();

	/**
	 * @param quads how many there is room for
	 * @param most how many there can ever be
	 */
	VisibleQuads(Program pick, long quads, long most) {
		this.pick = pick;
		list = Buffer.large(1 << 16, 4 * most);
		last = new Found(quads);
		next = new Found(quads);
	}

	/** @param next which works on the same buffers */
	void pickWith(Program next) {
		pick = next;
	}

	static Program tallyProgram() {
		return Program.compute("tally");
	}

	/** @param quads there is room for that many now */
	void grow(long quads) {
		for (var found : new Found[] {last, next}) {
			long before = found.visible.size();
			if (found.visible.ensure(quads / Quads.BLOCK * 4, true)) {
				found.visible.clear(before, found.visible.size() - before);
			}
		}
	}

	/** The next picture does not start with these. */
	void forget(int first, int quads) {
		last.visible.clear((long) first / Quads.BLOCK * 4, 4L * Quads.whole(quads) / Quads.BLOCK);
	}

	/** The next picture starts with nothing. */
	void forgetAll() {
		last.visible.clear();
		last.chunks = 0;
	}

	/** Makes room for what this picture finds. */
	void begin() {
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

	/** For the first test, which hands on whole blocks. */
	void bindWork() {
		next.frame.bindStorage(4);
		work.bindStorage(5);
	}

	/** The second test, for each quad in these blocks. What it reads about them has to be bound already. */
	void pick(DepthTest test, Viewpoint viewpoint) {
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		work.bindStorage(1);
		next.visible.bindStorage(2);
		list.bindStorage(3);
		next.frame.bindStorage(4);
		last.visible.bindStorage(6);
		pick.use();
		pick.set("Region", listing.blocks);
		pick.set("ListStarts", listing.starts[0], listing.starts[1], listing.starts[2], listing.starts[3]);
		test.describe(pick, viewpoint);
		next.frame.bind(GL43C.GL_DISPATCH_INDIRECT_BUFFER);
		GL43C.glDispatchComputeIndirect(0);
		GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		tally.use();
		tally.set("Chunks", listing.chunks);
		GL43C.glDispatchCompute((6 * listing.chunks + 31) / 32, 1, 1);
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
	}

	/** The next picture starts with what this one found. */
	void keep() {
		// Buffers are cleared, copied and grown between frames, after what the shaders wrote
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		var found = next;
		next = last;
		last = found;
	}

	/** Draws a layer of what a picture found. Everything else has to be bound already. */
	static void draw(Found found, int layer) {
		draw(found, layer, 0, 2 * found.chunks);
	}

	/** Only the quads that the picture before it did not find. */
	static void drawNew(Found found, int layer) {
		draw(found, layer, found.chunks, found.chunks);
	}

	private static void draw(Found found, int layer, int first, int draws) {
		if (draws > 0) {
			found.frame.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
			drawIndirect(QuadLists.offset(layer, found.chunks) + (long) first * COMMAND_BYTES, draws);
		}
	}

	/** @param offset of the first draw in the buffer that is bound for them */
	static void drawIndirect(long offset, int draws) {
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, draws, COMMAND_BYTES);
	}

	Stream<Buffer> buffers() {
		return Stream.of(work, list, last.visible, last.frame, next.visible, next.frame, emptyFrame);
	}
}
