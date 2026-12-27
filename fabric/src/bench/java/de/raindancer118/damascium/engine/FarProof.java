package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import java.util.function.IntSupplier;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * The count of docs/proof/far.md: puts back the depth from before the far terrain, draws every listed face without any test, and compares
 * each pixel with what {@link FarTerrain} had there. If nothing is wrong, this leaves everything as it was.
 */
public final class FarProof {
	private static int frames;
	private static long missing;
	private static final float STEP = 1.01F / 255;
	private static final int SHOWN = 20; // missing pixels in the log
	private static long extra;
	private static long covered;
	private static long drawn;
	private static long all;
	/** Pixels whose color is more than a step of 1/255 away from what the face itself would give them, and how far they are away. */
	private static long discolored;
	private static double farthest;
	private static double sum;

	/** The depth that was there before, usually that of terrain nearby. */
	private static FloatBuffer before = MemoryUtil.memAllocFloat(1);

	private FarProof() {}

	/** Before {@link FarTerrain} draws. */
	public static void begin(int depthTexture, int width, int height) {
		before = MemoryUtil.memRealloc(before, width * height).clear();
		read(depthTexture, before);
	}

	public static void check(Object renderer, FarTerrain.Programs with, Matrix4f view, Matrix4f projection,
			Vec3 camera, int depthTexture, int width, int height, boolean isStill) {
		var terrain = (FarTerrain) renderer;
		int[] solid = entries(terrain, FarTerrain.SOLID);
		int[] plants = with.plants() == null ? new int[0] : entries(terrain, FarTerrain.PLANTS);
		if (solid.length + plants.length == 0) {
			return;
		}
		var real = MemoryUtil.memAllocFloat(width * height);
		var full = MemoryUtil.memAllocFloat(width * height);
		read(depthTexture, real);
		GL45C.glTextureSubImage2D(depthTexture, 0, 0, 0, width, height, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, before);
		var picture = new FarTerrain.Picture(new Viewpoint(view, projection, camera), width, height, isStill);
		// The plants before had it off
		RenderSystem.enableCull();
		terrain.bindListed(with.solid(), FarTerrain.SOLID, picture);
		var colors = MemoryUtil.memAllocFloat(4 * width * height);
		var faces = MemoryUtil.memAllocFloat(4 * width * height);
		GL11C.glReadPixels(0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_FLOAT, colors);
		draw(solid);
		if (plants.length > 0) {
			terrain.bindListed(with.plants(), FarTerrain.PLANTS, picture);
			draw(plants);
		}
		GL11C.glReadPixels(0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_FLOAT, faces);
		read(depthTexture, full);
		if (IntStream.range(0, width * height).anyMatch(i -> full.get(i) < real.get(i))) {
			GL45C.glTextureSubImage2D(depthTexture, 0, 0, 0, width, height, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, real);
			nameMissing(terrain, with.solid(), FarTerrain.SOLID, solid, picture);
			nameMissing(terrain, with.plants(), FarTerrain.PLANTS, plants, picture);
			GL45C.glTextureSubImage2D(depthTexture, 0, 0, 0, width, height, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, full);
		}
		TerrainRenderer.release();
		for (int i = 0; i < width * height; i++) {
			if (full.get(i) < real.get(i) && missing++ < SHOWN) {
				System.out.println(("DUEL FAILED far terrain is missing at %d, %d of picture %d, seen from %.5f %.5f %.5f: "
						+ "depth %a, but %a without a test and %a before").formatted(i % width, i / width, frames, camera.x, camera.y,
								camera.z,
								real.get(i), full.get(i), before.get(i)));
			}
			extra += full.get(i) > real.get(i) ? 1 : 0;
			covered += full.get(i) < before.get(i) ? 1 : 0;
			float away = 0;
			for (int channel = 0; channel < 3; channel++) {
				away = Math.max(away, Math.abs(colors.get(4 * i + channel) - faces.get(4 * i + channel)));
			}
			discolored += away > STEP ? 1 : 0;
			farthest = Math.max(farthest, away);
			sum += away;
		}
		MemoryUtil.memFree(colors);
		MemoryUtil.memFree(faces);
		MemoryUtil.memFree(real);
		MemoryUtil.memFree(full);
		frames++;
		all += solid.length + plants.length;
		drawn += CullingNumbers.quads(terrain.visible.last);
	}

	/** Says which faces are in front of the picture that is there. */
	private static void nameMissing(FarTerrain terrain, IntSupplier program, int layer, int[] faces, FarTerrain.Picture picture) {
		if (faces.length == 0) {
			return;
		}
		if (layer == FarTerrain.SOLID) {
			RenderSystem.enableCull();
		}
		terrain.bindListed(program, layer, picture);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.colorMask(false, false, false, false);
		RenderSystem.depthFunc(GL11C.GL_LESS);
		int[] found = ProofQuads.narrow(faces, true).limit(SHOWN).toArray();
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthMask(true);
		var camera = picture.viewpoint().camera();
		for (int face : found) {
			var mesh = terrain.listed.stream().filter(one -> face >= one.first && face < one.first + one.count).findFirst().orElseThrow();
			int[] words = new int[FarQuads.BYTES / 4];
			GL45C.glGetNamedBufferSubData(terrain.entries.id(), (long) face * FarQuads.BYTES, words);
			System.out.println("DUEL the missing face has side %d, from the camera %.5f %.5f %.5f, size %d %d, layer %d".formatted(
					words[2] >>> 29,
					mesh.x + (words[0] & 0xFFFF) - camera.x, mesh.y + (words[0] >>> 16) - camera.y, mesh.z + (words[1] & 0xFFFF) - camera.z,
					words[1] >>> 16, words[2] & 0xFFFF, layer));
		}
	}

	private static int[] entries(FarTerrain terrain, int layer) {
		return terrain.listed.stream().filter(mesh -> mesh.layer == layer)
				.flatMapToInt(mesh -> IntStream.range(mesh.first, mesh.first + mesh.count)).toArray();
	}

	private static void draw(int[] entries) {
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		ProofQuads.bindList(entries, FarTerrain.LIST_BINDING);
		ProofQuads.drawListed(entries.length);
	}

	private static void read(int texture, FloatBuffer into) {
		GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS);
		GL45C.glGetTextureImage(texture, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, into);
	}

	/** For the report, then starts over. Empty without far terrain. */
	static String result() {
		int count = frames;
		if (count == 0) {
			return "";
		}
		var text = String.format(
				" | far terrain: missing %d, extra %d in %d pictures with %,d pixels each, %,d of %,d faces drawn, "
						+ "%,d pixels of another color, by %.6f on average and %.3f at most",
				missing, extra, count, covered / count, drawn / count, all / count, discolored / count, sum / Math.max(1, covered),
				farthest);
		frames = 0;
		missing = extra = covered = drawn = all = discolored = 0;
		farthest = sum = 0;
		return text;
	}
}
