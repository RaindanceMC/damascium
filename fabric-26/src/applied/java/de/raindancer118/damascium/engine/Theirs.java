package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Predicate;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.SectionCompiler;

/** What Minecraft makes of a section, and how it gets that on the screen. */
final class Theirs {
	/** Takes one quad as {@link Quads} stores it. */
	interface Taker {
		void take(int layer, int[] quad);
	}

	private Theirs() {}

	/**
	 * @param results what the compiler made of the same section
	 * @param hidden whether to leave out the block at this index
	 */
	static void quads(Place place, int y, BlockModels models, boolean smooth, SectionCompiler.Results results, Predicate<Integer> hidden,
			Taker to) {
		results.renderedLayers.forEach((layer, mesh) -> {
			var data = mesh.vertexBuffer().duplicate().order(ByteOrder.nativeOrder());
			int count = mesh.drawState().vertexCount() / 4;
			int start = data.position();
			int corners = start + count * layer.vertexBufferFaceSize();
			int size = layer.vertexBufferBakedFaceSize() / 4;
			for (int i = 0; i < count; i++) {
				int at = start + i * layer.vertexBufferFaceSize();
				if (hidden.test(block(data, at))) {
					continue;
				}
				int[] quad = new int[Quads.INTS];
				for (int corner = 0; corner < 4; corner++) {
					int model = corners + data.getInt(at + 20) * layer.vertexBufferBakedFaceSize() + corner * size;
					int color = data.get(at + 5) & 0xFF | (data.get(at + 6) & 0xFF) << 8 | (data.get(at + 7) & 0xFF) << 16
							| data.get(at + 8 + corner) << 24;
					int light = data.get(at + 12 + 2 * corner) & 0xFF | (data.get(at + 13 + 2 * corner) & 0xFF) << 16;
					long uv = data.getLong(model + 12);
					Quads.corner(quad, corner * Quads.CORNER_INTS, 0, 0, 0, color, UVPair.unpackU(uv), UVPair.unpackV(uv), light);
					quad[4 * corner] = sum(place(data, at), data.getFloat(model))
							| sum(place(data, at + 1), data.getFloat(model + 4)) << 16;
					quad[4 * corner + 1] = quad[4 * corner + 1] & 0xFFFF0000 | sum(place(data, at + 2), data.getFloat(model + 8));
				}
				to.take(Layer.of(layer), quad);
			}
		});
	}

	/** Rounds before it adds the block, like the mesher. Afterwards some corners would lie one step further in some blocks, 1/2048. */
	private static int sum(float block, float corner) {
		return block == (int) block ? Quads.position(corner) + (int) block * 2048 : Quads.position(block + corner);
	}

	private static float place(ByteBuffer data, int at) {
		return SectionBufferBuilder.unpackPositionChannel(data.get(at));
	}

	/** @return the index in the section */
	private static int block(ByteBuffer data, int at) {
		return Math.round(place(data, at + 1)) << 8 | Math.round(place(data, at + 2)) << 4 | Math.round(place(data, at));
	}

	/** @return the quad with its colours the way Minecraft stores them */
	static int[] shown(int[] quad) {
		return quad;
	}
}
