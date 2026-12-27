package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.BlockMark;
import de.raindancer118.damascium.shading.TerrainPasses;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/** Where the engine asks for the shader pack of the next picture. */
public final class PackSource {
	/** Stands for a shadow map without any limit. */
	private static final float ENDLESS = 1E9F;
	/** Packs smooth edges by moving the picture by up to half a pixel per frame. */
	private static final float MOVED_PIXELS = 2;
	/** Left if it is known by how much, which leaves the rounding. */
	private static final float KNOWN_PIXELS = 0.125F;
	/** The one asked for last, so that nobody asks the pack for every block again. */
	static Look last;

	/** What the pack says about blocks and light. */
	record Look(TerrainPasses passes) implements PackLook {
		@Override
		public int mark(BlockState state) {
			return BlockMark.of(passes.id(state), false, state.getLightEmission());
		}

		@Override
		public int liquidMark(BlockState state) {
			return BlockMark.of(passes.id(state.getFluidState().createLegacyBlock()), true, state.getLightEmission());
		}

		@Override
		public int layer(BlockState state, int layer) {
			int usual = PackPainter.layerOfPack(layer);
			int wish = passes.layer(state, usual);
			return wish == usual ? layer : PackPainter.layerOfOurs(wish);
		}

		@Override
		public float occlusion() {
			return passes.occlusion();
		}

		@Override
		public boolean everyShadow() {
			return passes.everyShadow();
		}

		@Override
		public ShadowLight light() {
			float reach = passes.shadowReach();
			return passes.everyShadow() || reach == 0 ? null
					: new ShadowLight(passes.lightDirection(), reach < 0 ? ENDLESS : reach, Float.MAX_VALUE, passes.closeReach());
		}

		@Override
		public boolean isShadow() {
			return passes.isShadow();
		}
	}

	private PackSource() {}

	/** Whether a pack draws the picture. */
	public static boolean isOn() {
		return TerrainPasses.current() != null;
	}

	/** Whether that draws far terrain itself. */
	public static boolean drawsHorizon() {
		return isOn() && TerrainPasses.current().drawsHorizon();
	}

	/** @return whether this graphics card and its driver let packs draw the terrain */
	static boolean isPossible() {
		return Visibility.isPossible(ComputeDevice.of(RenderSystem.getDevice())) && PackPainter.isPossible();
	}

	/** @return null while the terrain has Minecraft's look */
	static PackLook look() {
		if (!isPossible()) {
			return null;
		}
		PackPainter.introduce();
		var passes = TerrainPasses.current();
		if (passes == null) {
			last = null;
		} else if (last == null || last.passes != passes) {
			last = new Look(passes);
		}
		return last;
	}

	/** @return how far corners may be from where the meshes have them, null if they stay there */
	static SectionsInView.Movement movement() {
		return last != null ? PackPainter.movement(last.passes) : Mood.now().isMoving() ? Mood.now() : null;
	}

	/** @return how many blocks a pack may shift the picture for each block of distance. See docs/PROOF.md, lemma 8 */
	static float shiftPerBlock(Matrix4f projection, int width, int height) {
		if (last == null) {
			return 0;
		}
		float pixels = last.passes.shift() == null ? MOVED_PIXELS : KNOWN_PIXELS;
		return pixels * Math.max(2 / (Math.abs(projection.m00()) * width), 2 / (Math.abs(projection.m11()) * height));
	}

	/** @return whether nobody can tell what is hidden, because the pack puts things elsewhere */
	static boolean mayHideMore() {
		return last != null && last.passes.reshapes();
	}

	/** @return whether the terrain that was built for one look is right for the other one as well */
	static boolean isAlike(PackLook built, PackLook now) {
		return built == now || built instanceof Look before && now instanceof Look next && next.passes.needsMeshesOf(before.passes);
	}
}
