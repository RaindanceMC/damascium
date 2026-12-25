package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.ARBIndirectParameters;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

/**
 * Draws the terrain onto the shadow map of a shader pack, but only the sections whose shadow can fall into the picture. The processor
 * narrows them down to those the light reaches, a compute shader does the rest. See docs/PROOF.md, lemmas 6, 38 and 40.
 */
final class ShadowMapRenderer {
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	/** Two runs of the solid layer, then one per layer. See cull.csh. */
	private static final int LISTS = 5;
	/** How many blocks faces can reach out of their section at most, see the bounds in cull.csh. */
	private static final int LEANING_BLOCKS = 8;
	/** Stands for a map without any limit. */
	private static final float ENDLESS = 1E9F;

	private final ComputeRenderer terrain;
	private final PackPainter pack;
	private final Program cull;
	final ShadowCasters opaque = new ShadowCasters();
	final ShadowCasters translucent = new ShadowCasters();
	private final Buffer order = new Buffer(1 << 12);
	private final Buffer commands = new Buffer(1 << 12);
	private final Buffer lengths = new Buffer(QuadLists.COUNTER_BYTES * LISTS);
	/** The card can read how many draws there are, so those with nothing to draw do not even get into the list. */
	private final boolean isCounted;
	private int opaqueCount;
	private int translucentCount;

	ShadowMapRenderer(ComputeRenderer terrain, PackPainter pack) {
		this.terrain = terrain;
		this.pack = pack;
		isCounted = isCounted();
		cull = cullProgram();
	}

	private static boolean isCounted() {
		// Minecraft asks for OpenGL 3.2 and gets exactly that number, whatever the driver can do
		return GL.getCapabilities().GL_ARB_indirect_parameters;
	}

	static Program cullProgram() {
		return Program.compute("cull", "SHADOW", isCounted() ? "COUNTED" : "UNCOUNTED");
	}

	/** @return what throws shadows, null if everything has to be on the map or nothing */
	ShadowLight light() {
		if (pack.passes.everyShadow() || pack.passes.shadowReach() == 0) {
			return null;
		}
		return new ShadowLight(pack.passes.lightDirection(), reach(), pack.shadowDepth(), pack.passes.closeReach());
	}

	private float reach() {
		float reach = pack.passes.shadowReach();
		return reach < 0 ? ENDLESS : reach;
	}

	/**
	 * One layer as the light sees it. The first one works out for all of them which sections matter.
	 * @param lightView where it looks from
	 * @param picture view and projection of what the player sees
	 */
	void draw(int layer, Viewpoint lightView, Matrix4f picture) {
		if (layer == Layer.TRIPWIRE) {
			return;
		}
		if (layer == Layer.SOLID) {
			choose(lightView, picture);
		}
		int count = layer == Layer.TRANSLUCENT ? translucentCount : opaqueCount;
		if (count > 0) {
			var program = pack.begin(layer, PackPainter.Step.BOTH, lightView);
			if (program != null) {
				terrain.bindForPack(program);
				drawLists(layer, count);
			}
			pack.end(layer);
		}
		TerrainRenderer.release();
	}

	private void drawLists(int layer, int count) {
		commands.bind(GL40C.GL_DRAW_INDIRECT_BUFFER);
		for (int list = layer == Layer.SOLID ? 0 : layer + 1; list <= layer + 1; list++) {
			long offset = (long) list * opaqueCount * COMMAND_BYTES;
			if (isCounted) {
				lengths.bind(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB);
				ARBIndirectParameters.glMultiDrawElementsIndirectCountARB(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset,
						(long) QuadLists.COUNTER_BYTES * list, count, COMMAND_BYTES);
			} else {
				GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, offset, count, COMMAND_BYTES);
			}
		}
		if (isCounted) {
			// As long as it is bound, Mesa also cuts off the lists of draws that do not ask for it
			GL15C.glBindBuffer(ARBIndirectParameters.GL_PARAMETER_BUFFER_ARB, 0);
		}
	}

	private void choose(Viewpoint lightView, Matrix4f picture) {
		var camera = lightView.camera();
		var volume = pack.passes.everyShadow() ? new Vector4f[0] : ShadowVolume.planes(picture, pack.passes.lightDirection());
		var search = terrain.reach;
		// Whatever the search counts on stays on the map until the next one, even if the camera is already next door
		float reach = reach() + (search.isIn(camera.x, camera.y, camera.z) ? 0 : 16);
		var lit = search.light() != null && search.light().holdsFor(light()) ? search.lit() : null;
		int far = ShadowLight.sections(reach);
		translucent.update(terrain.translucent, terrain.ids::get, camera, far, lit);
		translucentCount = isAnyIn(volume, translucent.entries, camera) ? terrain.translucent.length : 0;
		if (translucentCount == 0) {
			pack.passes.noBlendedShadow();
		}
		if (opaque.update(terrain.opaque, terrain.ids::get, camera, far, lit)) {
			opaqueCount = opaque.entries.length;
			order.ensure(4L * opaqueCount, false);
			order.write(opaque.entries);
		}
		cull(volume, reach, lightView);
	}

	private boolean isAnyIn(Vector4f[] volume, int[] entries, Vec3 camera) {
		float more = LEANING_BLOCKS + pack.feedback.mostMovement();
		float size = 16 + 2 * more;
		for (int entry : entries) {
			var section = terrain.ids.get(ShadowCasters.id(entry));
			if (section == null) {
				continue;
			}
			float x = (float) (section.x * 16 - camera.x) - more;
			float y = (float) (section.y * 16 - camera.y) - more;
			float z = (float) (section.z * 16 - camera.z) - more;
			if (isClose(x, y, z, size) || ViewFrustum.touches(volume, volume.length, x, y, z, x + size, y + size, z + size)) {
				return true;
			}
		}
		return false;
	}

	/** @return whether a cube with this lowest corner is on the map, no matter where its shadow falls */
	private boolean isClose(float x, float y, float z, float size) {
		float reach = pack.passes.closeReach();
		return reach > 0 && Math.max(x, Math.max(y, z)) < reach && Math.min(x, Math.min(y, z)) + size > -reach;
	}

	/** Has the graphics card write the draws for what is in the volume and faces the light. */
	private void cull(Vector4f[] volume, float reach, Viewpoint lightView) {
		commands.ensure(((LISTS - 1L) * opaqueCount + terrain.translucent.length) * COMMAND_BYTES, false);
		lengths.clear();
		terrain.sections.bindStorage(0);
		lengths.bindStorage(2);
		cull.use();
		lightView.setCamera(cull, "CameraBlock", "CameraOffset");
		cull.set("PlaneCount", volume.length);
		cull.set("Planes", volume);
		cull.set("Reach", reach);
		cull.set("Close", pack.passes.closeReach());
		cull.set("Spare", pack.feedback.mostMovement());
		cull.set("Lit",
				pack.passes.everyShadow() ? -1 : ShadowVolume.sides(pack.passes.lightDirection(), pack.feedback.tilt.of(Layer.SOLID)));
		dispatch(order, opaqueCount, 0);
		dispatch(terrain.translucentIds, translucentCount, 1);
		GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT);
	}

	private void dispatch(Buffer order, int count, int water) {
		if (count == 0) {
			return;
		}
		order.bindStorage(1);
		commands.bindStorage(3);
		cull.set("Total", count);
		cull.set("Region", opaqueCount);
		cull.set("Water", water);
		GL43C.glDispatchCompute((count + 63) / 64, 1, 1);
	}

	Stream<Buffer> buffers() {
		return Stream.of(order, commands, lengths);
	}
}
