package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.shaders.Pass;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.EXTDepthBoundsTest;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;

/**
 * Leaves the sky out where the terrain of the same picture covers it, many packs paint it with one of their longest shaders. The colors of
 * far terrain likewise. See docs/proof/shading.md, 12 and 18.
 */
final class SkyBehindTerrain {
	/** Only the benchmark turns it off. */
	static boolean isDistantCovered = true;

	private final Pipeline pipeline;
	/** The color buffers that the sky is drawn into, one bit for each. Minecraft's own shaders draw into the first one. */
	private int skyBuffers = 1;
	/** Whether nobody can tell the difference. */
	private boolean isSafe;
	/** Those that the terrain of Distant Horizons is drawn into, 0 if somebody could tell that some of it is missing. */
	private int distantBuffers;
	/** Whether a whole picture went by without anything in the way. */
	private boolean hasWatched;
	/** Whether the sky is being drawn. */
	private boolean isBeforeTerrain;
	/** Whether the depth of the terrain is there already. */
	private boolean isEarly;
	/** The same, but until the next picture. */
	private boolean wasEarly;

	SkyBehindTerrain(Pipeline pipeline) {
		this.pipeline = pipeline;
	}

	/**
	 * @param sky the color buffers that the sky is drawn into, one bit for each
	 * @param terrain those that every opaque layer covers
	 * @param read those that anybody reads until the terrain is done
	 */
	static boolean isSafe(int sky, int terrain, int read, boolean readsDepth) {
		return (sky & ~terrain) == 0 && (sky & read) == 0 && !readsDepth;
	}

	/** Once all programs are linked: finds out whether leaving the sky out goes unseen. */
	void checkPrograms() {
		var skyPrograms = pipeline.draws.variants(false).filter(this::isSky).toList();
		for (var variant : skyPrograms) {
			skyBuffers |= bits(variant.program().drawBuffers);
		}
		if (!GL.getCapabilities().GL_EXT_depth_bounds_test || !pipeline.isEmpty(Pass.PREPARE) || !pipeline.terrain.hasSteadyDepth()
				|| skyPrograms.stream().anyMatch(SkyBehindTerrain::asksForShadow)) {
			return;
		}
		var before = Stream.of(skyPrograms.stream(), pipeline.draws.variants(true), pipeline.terrain.opaque(), pipeline.distant.early())
				.flatMap(all -> all)
				.map(variant -> variant.handle().linked);
		var readers = Stream.concat(before, pipeline.linked(Pass.SHADOWCOMP)).toList();
		int covered = pipeline.terrain.covered();
		int read = readers.stream().mapToInt(LinkedProgram::allColors).reduce(0, (one, other) -> one | other);
		isSafe = isSafe(skyBuffers, covered, read, readers.stream().anyMatch(linked -> linked.units.get(TextureUnits.DEPTHS)));
		if (isSafe && pipeline.distant.terrain != null) {
			int distant = bits(pipeline.distant.terrain.variant.program().drawBuffers);
			distantBuffers = isSafe(distant, covered, read, false) ? distant : 0;
		}
	}

	/** The shadow comes before the sky now, and without this after it. So nothing of the sky may look at the shadow. */
	private static boolean asksForShadow(ProgramVariant variant) {
		var linked = variant.handle().linked;
		return linked.usesImages || Pipeline.hasOwnStage(variant.handle().shader)
				|| linked.units.stream().anyMatch(TextureUnits::isOfShadow);
	}

	/** @return one bit for each of the buffers */
	static int bits(int[] buffers) {
		int bits = 0;
		for (int buffer : buffers) {
			bits |= 1 << buffer;
		}
		return bits;
	}

	private boolean isSky(ProgramVariant variant) {
		var dimension = pipeline.dimension;
		return variant.program() == dimension.program(ProgramId.SKY_BASIC)
				|| variant.program() == dimension.program(ProgramId.SKY_TEXTURED);
	}

	/** @return all that may hold something else until the terrain covers it, one bit for each of the buffers */
	int lostBuffers() {
		return skyBuffers | distantBuffers;
	}

	/** Whether Distant Horizons only has to draw the depth where there is one of the terrain already. */
	boolean coversDistant() {
		return isDistantCovered && wasEarly && isSafe && distantBuffers != 0;
	}

	boolean isPossible() {
		return isSafe;
	}

	/** Before the first thing of the sky. */
	void begin(TerrainPasses.Early terrain, Matrix4f view, Matrix4f projection, Vec3 camera) {
		isBeforeTerrain = true;
		isEarly = isSafe && hasWatched && terrain != null && terrain.draw(view, projection, camera);
		wasEarly = isEarly;
		hasWatched = true;
	}

	/** Before the terrain gets its colors. */
	void end() {
		isBeforeTerrain = false;
		isEarly = false;
	}

	/**
	 * For everything that is drawn but the terrain and the shadow.
	 * @return whether {@link #stop} has to follow
	 */
	boolean start(ProgramVariant variant, RenderStage stage) {
		if (!isBeforeTerrain) {
			return false;
		}
		boolean isDeep = GlStateManager.DEPTH.mask;
		var linked = variant.handle().linked;
		// This picture already counts on it, the next one does not
		isSafe &= !isDeep && isSafe(skyBuffers, skyBuffers, linked.allColors(), linked.units.get(TextureUnits.DEPTHS));
		if (!isEarly || isDeep || !Substitutes.SKY.contains(stage) || !isSky(variant)) {
			return false;
		}
		GL11C.glEnable(EXTDepthBoundsTest.GL_DEPTH_BOUNDS_TEST_EXT);
		EXTDepthBoundsTest.glDepthBoundsEXT(1, 1);
		return true;
	}

	void stop() {
		GL11C.glDisable(EXTDepthBoundsTest.GL_DEPTH_BOUNDS_TEST_EXT);
	}
}
