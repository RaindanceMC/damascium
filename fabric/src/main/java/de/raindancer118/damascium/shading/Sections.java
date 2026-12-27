package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import de.raindancer118.damascium.shaders.RenderStage;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;

/**
 * Terrain that Minecraft builds itself: all of it without the engine, otherwise what other mods add to it.
 *
 * <p>A pack wants to know which block a quad belongs to. Each vertex has one byte to spare behind its normal, and the four of a quad
 * together have room for a {@link BlockMark}.
 */
public final class Sections {
	// In bytes, and the places within a vertex
	private static final int VERTEX_SIZE = DefaultVertexFormat.BLOCK.getVertexSize();
	private static final int NORMAL = VERTEX_SIZE - 4;
	private static final int SPARE = VERTEX_SIZE - 1;
	/** Water keeps away twice as far from the sides of its block. */
	private static final float INSIDE = 0.0005F;

	private Sections() {}

	static RenderStage stage(RenderType type) {
		if (type == RenderType.solid()) {
			return RenderStage.TERRAIN_SOLID;
		}
		if (type == RenderType.cutoutMipped()) {
			return RenderStage.TERRAIN_CUTOUT_MIPPED;
		}
		if (type == RenderType.cutout()) {
			return RenderStage.TERRAIN_CUTOUT;
		}
		return type == RenderType.tripwire() ? RenderStage.TRIPWIRE : RenderStage.TERRAIN_TRANSLUCENT;
	}

	/** To be called where the section was built. Without a pack nobody reads the marks. */
	public static void mark(SectionCompiler.Results results, SectionPos at, BlockAndTintGetter level) {
		var pipeline = Shading.pipeline();
		if (pipeline == null) {
			return;
		}
		results.renderedLayers.forEach((type, mesh) -> {
			var vertices = mesh.vertexBuffer();
			for (int quad = mesh.drawState().vertexCount() / 4 - 1; quad >= 0; quad--) {
				var block = block(vertices, quad);
				put(vertices, quad, BlockMark.at(mark(pipeline.packIds, type, level, at.origin().offset(block)), block.getX(), block.getY(),
						block.getZ()));
			}
		});
	}

	/** @param type the layer that the quad is in */
	private static int mark(PackIds packIds, RenderType type, BlockAndTintGetter level, BlockPos pos) {
		var state = level.getBlockState(pos);
		var fluid = state.getFluidState();
		var liquid = fluid.createLegacyBlock();
		// A plant in the water is in another layer than the water
		if (!fluid.isEmpty() && ItemBlockRenderTypes.getRenderLayer(fluid) == type
				&& (state == liquid || ItemBlockRenderTypes.getChunkRenderType(state) != type)) {
			return BlockMark.of(packIds.block(liquid), true, state.getLightEmission());
		}
		return state.isAir() ? 0 : BlockMark.of(packIds.block(state), false, state.getLightEmission());
	}

	/** @return where in its section the block of a quad is */
	static BlockPos block(ByteBuffer vertices, int quad) {
		int first = 4 * quad * VERTEX_SIZE;
		int[] at = new int[3];
		for (int axis = 0; axis < 3; axis++) {
			float middle = 0;
			for (int corner = 0; corner < 4; corner++) {
				middle += vertices.getFloat(first + corner * VERTEX_SIZE + 4 * axis) / 4;
			}
			at[axis] = Mth.clamp(Mth.floor(middle - INSIDE * Integer.signum(vertices.get(first + NORMAL + axis))), 0, 15);
		}
		return new BlockPos(at[0], at[1], at[2]);
	}

	/** Spreads a mark over the spare bytes of a quad. */
	static void put(ByteBuffer vertices, int quad, int mark) {
		for (int corner = 0; corner < 4; corner++) {
			vertices.put((4 * quad + corner) * VERTEX_SIZE + SPARE, (byte) (mark >>> 8 * corner));
		}
	}
}
