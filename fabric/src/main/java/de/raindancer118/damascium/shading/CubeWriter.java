package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/**
 * Writes the cube of a model in one go, in the format of entities. With a shader pack every mob is built twice, for its shadow and for
 * the picture, and Minecraft's way asks the builder for each vertex anew. See docs/proof/shading.md, 9.
 */
public final class CubeWriter {
	/** A builder that takes whole cubes */
	public interface Target {
		/** @return false if the vertices have to be written one by one */
		boolean damascium$write(ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color);
	}

	private CubeWriter() {
	}

	/** How many vertices they have */
	public static int count(ModelPart.Polygon[] polygons) {
		int count = 0;
		for (var polygon : polygons) {
			count += polygon.vertices.length;
		}
		return count;
	}

	/** Only for machines that store the lowest byte first */
	public static void write(long to, ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color) {
		var matrix = pose.pose();
		var moved = new Vector3f();
		int paint = FastColor.ABGR32.fromArgb32(color);
		for (var polygon : polygons) {
			pose.transformNormal(polygon.normal, moved);
			int normal = part(moved.x) | part(moved.y) << 8 | part(moved.z) << 16;
			for (var vertex : polygon.vertices) {
				matrix.transformPosition(vertex.pos.x / 16.0F, vertex.pos.y / 16.0F, vertex.pos.z / 16.0F, moved);
				MemoryUtil.memPutFloat(to, moved.x);
				MemoryUtil.memPutFloat(to + 4, moved.y);
				MemoryUtil.memPutFloat(to + 8, moved.z);
				MemoryUtil.memPutInt(to + 12, paint);
				MemoryUtil.memPutFloat(to + 16, vertex.u);
				MemoryUtil.memPutFloat(to + 20, vertex.v);
				MemoryUtil.memPutInt(to + 24, overlay);
				MemoryUtil.memPutInt(to + 28, light);
				MemoryUtil.memPutInt(to + 32, normal);
				to += 36;
			}
		}
	}

	private static int part(float value) {
		return (int) (Mth.clamp(value, -1, 1) * 127) & 0xFF;
	}
}
