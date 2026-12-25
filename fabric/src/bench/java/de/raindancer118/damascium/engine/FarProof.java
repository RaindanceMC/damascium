package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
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
	private static long extra;
	private static long covered;
	private static long drawn;
	private static long all;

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
		draw(solid);
		if (plants.length > 0) {
			terrain.bindListed(with.plants(), FarTerrain.PLANTS, picture);
			draw(plants);
		}
		TerrainRenderer.release();
		read(depthTexture, full);
		for (int i = 0; i < width * height; i++) {
			missing += full.get(i) < real.get(i) ? 1 : 0;
			extra += full.get(i) > real.get(i) ? 1 : 0;
			covered += full.get(i) < before.get(i) ? 1 : 0;
		}
		MemoryUtil.memFree(real);
		MemoryUtil.memFree(full);
		frames++;
		all += solid.length + plants.length;
		drawn += CullingNumbers.quads(terrain.visible.last);
	}

	private static int[] entries(FarTerrain terrain, int layer) {
		return terrain.listed.stream().filter(mesh -> mesh.layer == layer)
				.flatMapToInt(mesh -> IntStream.range(mesh.first, mesh.first + mesh.count)).toArray();
	}

	private static void draw(int[] entries) {
		RenderSystem.colorMask(false, false, false, false);
		RenderSystem.depthMask(true);
		ProofQuads.bindList(entries, FarTerrain.LIST_BINDING);
		ProofQuads.drawListed(entries.length);
		RenderSystem.colorMask(true, true, true, true);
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
		var text = String.format(" | far terrain: missing %d, extra %d in %d pictures with %,d pixels each, %,d of %,d faces drawn",
				missing,
				extra, count, covered / count, drawn / count, all / count);
		frames = 0;
		missing = extra = covered = drawn = all = 0;
		return text;
	}
}
