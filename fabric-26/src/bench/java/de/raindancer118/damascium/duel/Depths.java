package de.raindancer118.damascium.duel;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import de.raindancer118.damascium.vulkan.ComputeShader;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * How far away everything in a picture is. Which one of two faces in the same place is seen depends on the order they are drawn in, but
 * their depth is the same. So where that differs between two pictures, something is missing in one of them.
 */
public final class Depths {
	private static final int GROUP = 8;
	private static final String KERNEL = """
			layout(local_size_x = 8, local_size_y = 8) in;
			layout(binding = 0) uniform sampler2D Picture;
			layout(std430, binding = 1) writeonly buffer Numbers { uint numbers[]; };
			layout(push_constant) uniform Push { uint width; uint height; };
			void main() {
				uvec2 at = gl_GlobalInvocationID.xy;
				if (at.x < width && at.y < height) {
					numbers[at.y * width + at.x] = floatBitsToUint(texelFetch(Picture, ivec2(at), 0).r);
				}
			}
			""";

	private static ComputeShader kernel;
	/** Those of the last picture, null before the first one. */
	private static GpuBuffer kept;

	private Depths() {}

	/** Once in each picture that counts, after the world is drawn and before the depth is cleared for the hand. */
	public static void keep() {
		var card = FromCard.open();
		if (card == null) {
			return;
		}
		var picture = Here.picture(Minecraft.getInstance());
		long bytes = 4L * picture.width * picture.height;
		if (kernel == null) {
			kernel = card.kernel("depths", KERNEL, 8, ComputeShader.Slot.PICTURE, ComputeShader.Slot.STORAGE);
		}
		if (kept == null || kept.size() != bytes) {
			if (kept != null) {
				kept.close();
			}
			kept = card.memory("Duel depths", bytes, GpuBuffer.USAGE_COPY_SRC);
		}
		try (var bound = kernel.with(picture.getDepthTextureView(), kept)) {
			var work = card.work();
			work.barrier();
			work.run(bound, (picture.width + GROUP - 1) / GROUP, (picture.height + GROUP - 1) / GROUP, 1, picture.width, picture.height);
			work.finish();
		}
	}

	/**
	 * Right after a picture.
	 *
	 * @param then gets one number for each of its pixels, or null if there are none
	 */
	static void read(Consumer<int[]> then) {
		if (kept == null) {
			then.accept(null);
		} else {
			FromCard.read(kept, kept.size(), then);
		}
	}
}
