package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;

/** Finds out which quads are in a pixel, by drawing fewer and fewer of them as deep as the picture is there. */
final class QuadFinder {
	/** How to draw a quad once more to find out whether it is the one in a pixel. */
	private enum Way {
		TESTED, FILLED, IN_VIEW
	}

	private final ComputeRenderer gpu;
	private final Viewpoint viewpoint;
	/** Slots, in the order in which they are drawn. */
	private final int[] sections;
	private final StringBuilder text = new StringBuilder();

	private QuadFinder(ComputeRenderer gpu, Viewpoint viewpoint, int[] sections) {
		this.gpu = gpu;
		this.viewpoint = viewpoint;
		this.sections = sections;
	}

	/**
	 * Names all quads that are nearest in a pixel, in the complete picture and in the real one.
	 *
	 * @param complete a framebuffer
	 * @param completeColor its texture
	 */
	static String explain(ComputeRenderer gpu, Viewpoint viewpoint, int[] sections, int x, int y, int complete, int completeColor) {
		var finder = new QuadFinder(gpu, viewpoint, sections);
		finder.explain(x, y, complete, completeColor);
		return finder.text.toString();
	}

	private void explain(int x, int y, int complete, int completeColor) {
		var target = Minecraft.getInstance().getMainRenderTarget();
		int real = target.frameBufferId;
		text.append(String.format("%n   at %d %d, %08x instead of %08x", x, y, color(target.getColorTextureId(), x, y),
				color(completeColor, x, y)));
		find(x, y, complete, Way.TESTED);
		text.append("\n      where the real picture has");
		find(x, y, real, Way.TESTED);
		text.append("\n      and drawn the way without a test");
		find(x, y, real, Way.IN_VIEW);
		text.append("\n      and with all holes filled");
		find(x, y, real, Way.FILLED);
		var player = Minecraft.getInstance().player;
		text.append(String.format("%n      from %s, yaw %s, pitch %s. Around it", viewpoint.camera(), player.getYRot(), player.getXRot()));
		find(x + 1, y, complete, Way.TESTED);
		find(x - 1, y, complete, Way.TESTED);
		find(x, y + 1, complete, Way.TESTED);
		find(x, y - 1, complete, Way.TESTED);
	}

	private static int color(int texture, int x, int y) {
		int[] color = new int[1];
		GL45C.glGetTextureSubImage(texture, 0, x, y, 0, 1, 1, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, color);
		return color[0];
	}

	/** All quads exactly as deep as the given picture is there. */
	private void find(int x, int y, int picture, Way way) {
		int usual = GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC);
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int[] quads = ProofQuads.of(sections, layer);
			Layer.type(layer).setupRenderState();
			var program = switch (way) {
				case TESTED -> gpu.listPrograms[0][layer];
				case FILLED ->
					LatePrograms.ofTest(Program.draw("terrain", "LISTED", layer == Layer.SOLID ? "SINGLE" : "FLOWERS", "OPAQUE"));
				case IN_VIEW -> gpu.programs[layer];
			};
			Proof.prepare(gpu, program, layer, quads, viewpoint);
			TerrainRenderer.bindVertexArray(way == Way.IN_VIEW ? gpu.vertexArray : gpu.listArray);
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, picture);
			GL11C.glDepthFunc(GL11C.GL_EQUAL);
			GL11C.glColorMask(false, false, false, false);
			GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
			GL11C.glScissor(x, y, 1, 1);
			narrow(quads, 0, quads.length, layer, way);
			GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
			GL11C.glColorMask(true, true, true, true);
			GL11C.glDepthFunc(usual);
			Layer.type(layer).clearRenderState();
			GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
		}
	}

	/** Halves the range for as long as something in it is in the pixel. */
	private void narrow(int[] quads, int from, int to, int layer, Way way) {
		if (from == to) {
			return;
		}
		if (way != Way.IN_VIEW) {
			ProofQuads.bindList(Arrays.copyOfRange(quads, from, to), Proof.LIST_BINDING);
		}
		int pixels = ProofQuads.countPixels(() -> {
			if (way == Way.IN_VIEW) {
				drawInView(quads, from, to);
			} else {
				ProofQuads.drawListed(to - from);
			}
		});
		if (pixels == 0) {
			return;
		}
		if (to - from > 1) {
			narrow(quads, from, (from + to) / 2, layer, way);
			narrow(quads, (from + to) / 2, to, layer, way);
		} else {
			describe(quads[from], layer);
		}
	}

	/** As instances of their sections. */
	private void drawInView(int[] quads, int from, int to) {
		for (int slot : sections) {
			var section = ProofQuads.section(slot);
			if (section == null) {
				continue;
			}
			int first = from;
			while (first < to && !contains(section, quads[first])) {
				first++;
			}
			int last = first;
			while (last < to && contains(section, quads[last])) {
				last++;
			}
			if (last > first) {
				GL42C.glDrawElementsInstancedBaseVertexBaseInstance(GL11C.GL_TRIANGLES, 6 * (last - first), GL11C.GL_UNSIGNED_INT, 0, 1,
						4 * quads[first], slot);
			}
		}
	}

	private static boolean contains(Section section, int quad) {
		return quad >= section.base && quad < section.base + section.total;
	}

	/** After the engine is done with the frame. */
	static String describe(ComputeRenderer gpu, int quad, int layer) {
		var finder = new QuadFinder(gpu, null, null);
		finder.describe(quad, layer);
		finder.text.append(String.format("%n      stored %d frames ago, found in this frame: %b, in the last: %b", ProofQuads.age(quad),
				isIn(gpu.visible.last, quad), isIn(gpu.visible.next, quad)));
		return finder.text.toString();
	}

	private static boolean isIn(VisibleQuads.Found found, int quad) {
		int[] bits = new int[1];
		GL45C.glGetNamedBufferSubData(found.visible.id(), 4L * (quad / Quads.BLOCK), bits);
		return (bits[0] >>> quad % Quads.BLOCK & 1) != 0;
	}

	/** Where it is and which blocks are there, read from the graphics card. */
	private void describe(int quad, int layer) {
		int[] corners = new int[16];
		GL45C.glGetNamedBufferSubData(gpu.corners.buffer.id(), 64L * quad, corners);
		int[] origin = new int[4];
		GL45C.glGetNamedBufferSubData(gpu.origins.id(), 16L * (quad / 32), origin);
		text.append(String.format("%n      layer %d quad %d section %d %d %d:", layer, quad, origin[0] >> 4, origin[1] >> 4,
				origin[2] >> 4));
		double[] sum = new double[3];
		for (int corner = 0; corner < 4; corner++) {
			text.append(' ');
			for (int axis = 0; axis < 3; axis++) {
				double at = place(corners, corner, axis);
				text.append(String.format(axis == 0 ? "%.3f" : "/%.3f", at));
				sum[axis] += at / 4;
			}
		}
		text.append(String.format(" uv %.5f/%.5f light %x", (corners[3] & 0xFFFF) / 65536.0, (corners[3] >>> 16) / 65536.0,
				corners[1] >>> 16));
		var middle = BlockPos.containing(origin[0] + sum[0], origin[1] + sum[1], origin[2] + sum[2]);
		for (var at : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) {
			if (at.distManhattan(middle) < 2) {
				text.append(String.format(" %s=%s", at.toShortString().replace(" ", ""),
						Minecraft.getInstance().level.getBlockState(at).toString().replaceAll("Block.minecraft:(\\w+).", "$1")));
			}
		}
	}

	/** @return in blocks from the origin of the section */
	private static double place(int[] corners, int corner, int axis) {
		int bits = axis == 0 ? corners[4 * corner] : axis == 1 ? corners[4 * corner] >>> 16 : corners[4 * corner + 1];
		return (bits & 0xFFFF) / 2048.0 - 8;
	}
}
