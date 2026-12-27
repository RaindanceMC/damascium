package de.raindancer118.damascium.engine;

import java.util.function.Predicate;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;

/** What Minecraft makes of a section, and how it gets that on the screen. */
final class Theirs {
	/** Takes one quad as {@link Quads} stores it. */
	interface Taker {
		void take(int layer, int[] quad);
	}

	private Theirs() {}

	/**
	 * Asks the renderers of the compiler once more. In its buffers no corner says which block it belongs to.
	 *
	 * @param results what the compiler made of the same section
	 * @param hidden whether to leave out the block at this index
	 */
	static void quads(Place place, int y, BlockModels models, boolean smooth, SectionCompiler.Results results, Predicate<Integer> hidden,
			Taker to) {
		var region = place.copy(y);
		var blocks = new ModelBlockRenderer(smooth, true, models.colors());
		var fluids = new FluidRenderer(models.fluids());
		var pour = new MeshSink() {
			@Override
			void liquid(int layer) {
				to.take(layer, quad.clone());
			}
		};
		var liquids = new LiquidOutput(pour);
		BlockModelLighter.enableCaching();
		var start = SectionPos.of(place.x, y, place.z).origin();
		for (var pos : BlockPos.betweenClosed(start, start.offset(15, 15, 15))) {
			var state = region.getBlockState(pos);
			int x = pos.getX() & 15;
			int height = pos.getY() & 15;
			int z = pos.getZ() & 15;
			if (hidden.test(height << 8 | z << 4 | x)) {
				continue;
			}
			if (!state.getFluidState().isEmpty()) {
				fluids.tesselate(region, pos, liquids, state, state.getFluidState());
			}
			if (state.getRenderShape() != RenderShape.MODEL) {
				continue;
			}
			boolean opaque = ModelBlockRenderer.forceOpaque(models.holes(), state);
			BlockQuadOutput output = (besideX, besideY, besideZ, model, instance) -> {
				int[] quad = new int[Quads.INTS];
				for (int corner = 0; corner < 4; corner++) {
					long uv = model.packedUV(corner);
					int at = corner * Quads.CORNER_INTS;
					Quads.corner(quad, at, 0, 0, 0, MeshSink.stored(instance.getColor(corner)) | 0xFF000000, UVPair.unpackU(uv),
							UVPair.unpackV(uv),
							instance.getLightCoordsWithEmission(corner, model.materialInfo().lightEmission()));
					var position = model.position(corner);
					quad[at] = sum(besideX, position.x()) | sum(besideY, position.y()) << 16;
					quad[at + 1] = quad[at + 1] & 0xFFFF0000 | sum(besideZ, position.z());
				}
				to.take(opaque ? Layer.SOLID : Layer.of(model.materialInfo().layer()), quad);
			};
			blocks.tesselateBlock(output, x, height, z, region, pos, state, models.blocks().get(state), state.getSeed(pos));
		}
		BlockModelLighter.clearCache();
	}

	/** Rounds before it adds the block, like the mesher. Afterwards some corners would lie one step further in some blocks, 1/2048. */
	private static int sum(float block, float corner) {
		return block == (int) block ? Quads.position(corner) + (int) block * 2048 : Quads.position(block + corner);
	}

	/** @return the quad with its colours the way Minecraft stores them, which is after the shader has made them darker */
	static int[] shown(int[] quad) {
		int[] shown = quad.clone();
		for (int at = 2; at < shown.length; at += Quads.CORNER_INTS) {
			int brightness = shown[at] >>> 24;
			int dark = 0xFF000000;
			for (int shift = 0; shift < 24; shift += 8) {
				dark |= (shown[at] >> shift & 0xFF) * brightness / 255 << shift;
			}
			shown[at] = dark;
		}
		return shown;
	}
}
