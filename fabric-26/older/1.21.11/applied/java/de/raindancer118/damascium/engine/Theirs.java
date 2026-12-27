package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Predicate;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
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
		ItemBlockRenderTypes.setCutoutLeaves(models.holes());
		var blocks = new ModelBlockRenderer(models.colors());
		var liquids = new LiquidOutput(new MeshSink() {
			@Override
			void liquid(int layer) {
				to.take(layer, quad.clone());
			}
		});
		liquids.begin(models);
		var random = RandomSource.create();
		ModelBlockRenderer.enableCaching();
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
				liquids.liquid(region, pos, state, Layer.of(ItemBlockRenderTypes.getRenderLayer(state.getFluidState())));
			}
			if (state.getRenderShape() != RenderShape.MODEL) {
				continue;
			}
			random.setSeed(state.getSeed(pos));
			var parts = models.model(state).collectParts(random);
			if (parts.isEmpty()) {
				continue;
			}
			var offset = state.getOffset(pos);
			// Whole blocks are added later, see sum
			var pose = new PoseStack();
			pose.translate(offset.x == 0 ? 0F : x, offset.y == 0 ? 0F : height, offset.z == 0 ? 0F : z);
			pose.translate(offset);
			var corners = new Corners(offset.x == 0 ? x : 0, offset.y == 0 ? height : 0, offset.z == 0 ? z : 0,
					Layer.of(ItemBlockRenderTypes.getChunkRenderType(state)), to);
			if (smooth && Lit.maySmooth(state, parts)) {
				blocks.tesselateWithAO(region, parts, state, pos, pose, corners, true, OverlayTexture.NO_OVERLAY);
			} else {
				blocks.tesselateWithoutAO(region, parts, state, pos, pose, corners, true, OverlayTexture.NO_OVERLAY);
			}
		}
		ModelBlockRenderer.clearCache();
	}

	/** Collects four of them. The block counts from the corner of the section. */
	private static final class Corners implements VertexConsumer {
		private final int x;
		private final int y;
		private final int z;
		private final int layer;
		private final Taker to;
		private int[] quad = new int[Quads.INTS];
		private int corners;

		Corners(int x, int y, int z, int layer, Taker to) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.layer = layer;
			this.to = to;
		}

		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY,
				float normalZ) {
			int at = corners * Quads.CORNER_INTS;
			Quads.corner(quad, at, 0, 0, 0, MeshSink.stored(color) | 0xFF000000, u, v, light);
			quad[at] = Quads.position(x) + this.x * 2048 | Quads.position(y) + this.y * 2048 << 16;
			quad[at + 1] = quad[at + 1] & 0xFFFF0000 | Quads.position(z) + this.z * 2048;
			if (++corners == 4) {
				to.take(layer, quad);
				quad = new int[Quads.INTS];
				corners = 0;
			}
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setColor(int color) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv2(int block, int sky) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			throw new UnsupportedOperationException();
		}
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
