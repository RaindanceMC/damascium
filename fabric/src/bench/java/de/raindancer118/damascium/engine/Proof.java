package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.duel.Notes;
import de.raindancer118.damascium.shading.SkyProof;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;

/**
 * The count of docs/PROOF.md: draws every quad of every section in reach without any test into a picture of its own, and lets the graphics
 * card count the pixels in which the real one differs in any bit of color or depth. With a shader pack it counts the pixels in which any
 * quad would be nearer than what is there.
 */
public final class Proof {
	/** Where the programs that draw without a pack find their quads. */
	static final int LIST_BINDING = 2;
	/** Every so many frames the sections are drawn in the opposite order, too. */
	private static final int EVERY_BACKWARDS = 8;
	private static final int EVERY_TIE = 40;
	private static final String REPEATED = "repeated";
	private static final String UNTESTED = "in view";

	/** The complete picture, and once more: in the opposite order, or exactly the same. */
	private static final Picture FULL = new Picture();
	private static final Picture AGAIN = new Picture();
	private static final Notes NOTES = new Notes();
	private static Tally tally = new Tally();
	private static Buffer result;
	private static Program compare;
	private static int width;
	private static int height;
	private static boolean isEarly;

	private Proof() {}

	/** Everything since the last report. */
	private static final class Tally {
		int frames;
		int repeated;
		int untested;
		int badFrames;
		long missing;
		long extra;
		long ties;
		long orderTies;
		long orderFrames;
		long quads;
		long flaws;
		int flawedFrames;
		/** What the card counted as nearer with a pack, although it is exactly as deep. */
		long equal;
		/** What the culling allows a pack to do to the corners, empty without one. Goes on behind {@link #equal}. */
		String allowed = "";
	}

	/**
	 * How a picture is different from the complete one.
	 *
	 * @param missing pixels in which it is farther away
	 * @param extra pixels in which it is nearer
	 * @param ties pixels in which another quad in the same place has won
	 * @param where one that is missing or extra, x in the lower half and y in the upper
	 * @param tied one with a tie
	 * @param depth in the first of these places
	 * @param fullDepth what it should be there
	 */
	private record Difference(int missing, int extra, int ties, int where, int tied, float depth, float fullDepth) {
		int sum() {
			return missing + extra + ties;
		}
	}

	/** A copy of Minecraft's picture from before the terrain. */
	private static final class Picture {
		int id;
		int color;
		int depth;

		void copy() {
			var target = Minecraft.getInstance().getMainRenderTarget();
			GL45C.glDeleteFramebuffers(id);
			GL11C.glDeleteTextures(new int[] {color, depth});
			id = GL45C.glCreateFramebuffers();
			color = texture(target.getColorTextureId(), GL30C.GL_COLOR_ATTACHMENT0);
			depth = texture(target.getDepthTextureId(), GL30C.GL_DEPTH_ATTACHMENT);
			GL45C.glBlitNamedFramebuffer(target.frameBufferId, id, 0, 0, target.width, target.height, 0, 0, target.width, target.height,
					GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT, GL11C.GL_NEAREST);
		}

		/** Same format as Minecraft's own. */
		private int texture(int like, int attachment) {
			int format = GL45C.glGetTextureLevelParameteri(like, 0, GL11C.GL_TEXTURE_INTERNAL_FORMAT);
			int texture = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(texture, 1, format == GL11C.GL_DEPTH_COMPONENT ? GL45C.GL_DEPTH_COMPONENT24 : format, width, height);
			GL45C.glNamedFramebufferTexture(id, attachment, texture, 0);
			return texture;
		}
	}

	// What the mixins call. The types of the engine are not public, so they come as objects

	public static void stored(Object section, Object mesh) {
		ProofQuads.stored((Section) section, (Mesh) mesh);
	}

	/** Lets the next frame draw exactly what the last one did. */
	public static void freeze(Object renderer) {
		var gpu = (ComputeRenderer) renderer;
		gpu.isSameView = true;
		gpu.isChanged = false;
		gpu.tests = ComputeRenderer.ENOUGH_TESTS;
	}

	public static void begin(Object renderer) {
		if (renderer instanceof ComputeRenderer gpu && gpu.pack != null) {
			// Whether only the colors of the terrain are left to draw
			isEarly = gpu.isChosen && gpu.step == PackPainter.Step.DEPTH;
			SkyProof.beforeColors(isEarly);
			return;
		}
		var target = Minecraft.getInstance().getMainRenderTarget();
		width = target.width;
		height = target.height;
		FULL.copy();
		AGAIN.copy();
	}

	/** @param from where the picture is taken from */
	public static void end(Object renderer, Object from) {
		var viewpoint = (Viewpoint) from;
		tally.frames++;
		if (renderer instanceof ComputeRenderer gpu && gpu.pack != null) {
			SkyProof.afterColors(isEarly);
			checkPacked(gpu, 0, Layer.OPAQUE, viewpoint);
		} else {
			check((TerrainRenderer) renderer, viewpoint);
		}
		ProofQuads.nextFrame();
	}

	/** After the water was drawn with a shader pack. */
	public static void endTranslucent(Object renderer, Object from) {
		var gpu = (ComputeRenderer) renderer;
		if (gpu.pack != null) {
			checkPacked(gpu, Layer.TRANSLUCENT, Layer.TRANSLUCENT + 1, (Viewpoint) from);
		}
	}

	// Without a pack

	private static void check(TerrainRenderer terrain, Viewpoint viewpoint) {
		int[] sections = ProofQuads.slots(terrain, terrain.opaque);
		var target = Minecraft.getInstance().getMainRenderTarget();
		tally.quads += draw(terrain, FULL, sections, viewpoint);
		var difference = compare(target.getColorTextureId(), target.getDepthTextureId());
		drawAgain(terrain, sections, viewpoint);
		if (difference.ties > 0 && tally.frames % EVERY_TIE == 3 && NOTES.hasRoom()) {
			NOTES.add("%s", explain(terrain, viewpoint, sections, difference.tied));
		}
		TerrainRenderer.release();
		String way = way(terrain);
		tally.repeated += way.equals(REPEATED) ? 1 : 0;
		tally.untested += way.equals(UNTESTED) ? 1 : 0;
		tally.missing += difference.missing;
		tally.extra += difference.extra;
		tally.ties += difference.ties;
		if (difference.missing + difference.extra > 0) {
			tally.badFrames++;
			if (NOTES.hasRoom()) {
				NOTES.add("%s%n   frame %d: %d missing, %d extra, one at %d %d, depth %.9f instead of %.9f, %s, sections in reach %d",
						explain(terrain, viewpoint, sections, difference.where), tally.frames, difference.missing, difference.extra,
						difference.where & 0xFFFF, difference.where >>> 16, difference.depth, difference.fullDepth,
						way, sections.length);
			}
		}
	}

	/** Which quads were left out of the picture. */
	private static String way(TerrainRenderer terrain) {
		if (terrain instanceof ComputeRenderer gpu && !gpu.isDirect) {
			return gpu.isRepeated ? REPEATED : "tested";
		}
		return UNTESTED;
	}

	/** Tells what depends on the order of the sections alone, and whether the driver draws the same thing twice. */
	private static void drawAgain(TerrainRenderer terrain, int[] sections, Viewpoint viewpoint) {
		boolean isBackwards = tally.frames % EVERY_BACKWARDS == 1;
		int last = sections.length - 1;
		draw(terrain, AGAIN, isBackwards ? IntStream.rangeClosed(0, last).map(i -> sections[last - i]).toArray() : sections, viewpoint);
		var difference = compare(AGAIN.color, AGAIN.depth);
		if (isBackwards) {
			tally.orderTies += difference.ties;
			tally.orderFrames++;
		} else {
			tally.flaws += difference.sum();
			tally.flawedFrames += difference.sum() > 0 ? 1 : 0;
		}
	}

	private static String explain(TerrainRenderer terrain, Viewpoint viewpoint, int[] sections, int place) {
		return terrain instanceof ComputeRenderer gpu
				? QuadFinder.explain(gpu, viewpoint, sections, place & 0xFFFF, place >>> 16, FULL.id, FULL.color)
				: "";
	}

	/** @return how many quads that were */
	private static long draw(TerrainRenderer terrain, Picture picture, int[] sections, Viewpoint viewpoint) {
		long count = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int[] quads = ProofQuads.of(sections, layer);
			count += quads.length;
			Layer.type(layer).setupRenderState();
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, picture.id);
			if (terrain instanceof ComputeRenderer gpu) {
				prepare(gpu, gpu.listPrograms[0][layer], layer, quads, viewpoint);
				TerrainRenderer.bindVertexArray(gpu.listArray);
				ProofQuads.drawListed(quads.length);
			} else {
				terrain.prepare(terrain.programs[layer], layer, viewpoint);
				TerrainRenderer.bindVertexArray(terrain.vertexArray);
				ProofQuads.drawInPlace(quads);
			}
			Layer.type(layer).clearRenderState();
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
		}
		return count;
	}

	/** Everything that a program without a pack needs to draw these quads. */
	static void prepare(ComputeRenderer gpu, Program program, int layer, int[] quads, Viewpoint viewpoint) {
		gpu.prepare(program, layer, viewpoint);
		gpu.corners.buffer.bindStorage(0);
		gpu.origins.bindStorage(1);
		ProofQuads.bindList(quads, LIST_BINDING);
	}

	/** Compares a picture with the complete one. */
	private static Difference compare(int color, int depth) {
		if (compare == null) {
			compare = LatePrograms.ofTest(Program.compute("compare"));
			result = new Buffer(28);
		}
		int[] textures = {color, FULL.color, depth, FULL.depth};
		String[] names = {"ColorA", "ColorB", "DepthA", "DepthB"};
		compare.use();
		for (int i = 0; i < 4; i++) {
			GL45C.glBindTextureUnit(10 + i, textures[i]);
			compare.set(names[i], 10 + i);
		}
		result.clear();
		result.bindStorage(0);
		GL43C.glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1);
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		int[] found = new int[7];
		GL45C.glGetNamedBufferSubData(result.id(), 0, found);
		return new Difference(found[0], found[1], found[2], found[3], found[4], Float.intBitsToFloat(found[5]),
				Float.intBitsToFloat(found[6]));
	}

	// With a pack

	/**
	 * A pack paints into textures of its own, and whatever it likes. But its programs put a corner into the same place every time, so no
	 * quad of all sections in reach may be in front of what is there. Every pixel in which one is counts as missing.
	 */
	private static void checkPacked(ComputeRenderer gpu, int from, int to, Viewpoint viewpoint) {
		boolean isOpaque = from < Layer.OPAQUE;
		var feedback = gpu.pack.feedback;
		var tilt = feedback.tilt;
		var movements = feedback.movements;
		tally.allowed = String.format(
				" that only count as nearer | corners moved by up to %.3f, %.3f, %.3f, %.3f, faces turned by up to %.3f, %.3f, %.3f",
				movements[0].allowed(), movements[1].allowed(), movements[2].allowed(), movements[3].allowed(), tilt.of(Layer.SOLID),
				tilt.of(Layer.MIPPED), tilt.of(Layer.CUTOUT));
		int[] sections = ProofQuads.slots(gpu, isOpaque ? gpu.opaque : gpu.translucent);
		long before = tally.missing;
		// What is meant to end there is not missing. See docs/proof/horizon.md, theorem 3
		gpu.raiseEdge(isOpaque, viewpoint);
		for (int layer = from; layer < to; layer++) {
			int[] quads = ProofQuads.of(sections, layer);
			tally.quads += quads.length;
			var nearer = ProofQuads.findNearer(gpu, layer, quads, isOpaque, viewpoint);
			tally.missing += nearer.missing();
			tally.equal += nearer.counted() - nearer.missing();
			if (nearer.missing() > 0 && NOTES.hasRoom()) {
				var towards = viewpoint.view().invert(new Matrix4f()).transformDirection(new Vector3f(0, 0, -1));
				NOTES.add("%n   frame %d: %d missing in layer %d, sections in reach %d, from %s towards %s%s", tally.frames,
						nearer.missing(), layer, sections.length, viewpoint.camera(), towards, String.join("", nearer.which()));
			}
		}
		gpu.pack.lowerEdge();
		tally.badFrames += tally.missing > before ? 1 : 0;
		width = gpu.pack.passes.width();
		height = gpu.pack.passes.height();
		TerrainRenderer.release();
	}

	/** One line for the report, then starts over. */
	public static String result() {
		var all = tally;
		tally = new Tally();
		return String.format("proof: %d frames (%d repeated, %d without a test), %,d quads and %,d pixels each", all.frames, all.repeated,
				all.untested, all.quads / Math.max(1, all.frames), width * height)
				+ String.format(" | missing %d, extra %d, in %d frames", all.missing, all.extra, all.badFrames)
				+ String.format(" | ties per frame %.0f, from the order alone %.0f", (double) all.ties / Math.max(1, all.frames),
						(double) all.orderTies / Math.max(1, all.orderFrames))
				+ String.format(" | the same picture twice: %d differ, in %d frames", all.flaws, all.flawedFrames)
				+ (all.allowed.isEmpty() ? "" : " | " + all.equal + all.allowed) + ShadowProof.result() + SkyProof.result()
				+ FarProof.result() + EdgeProof.result() + NOTES.take();
	}
}
