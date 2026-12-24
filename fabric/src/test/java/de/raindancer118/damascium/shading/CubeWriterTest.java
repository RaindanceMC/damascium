package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.EnumSet;
import java.util.Random;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class CubeWriterTest {
	private static final int VERTEX = 36;

	/** Every byte but the last one of each vertex, which belongs to no attribute. */
	@Test
	void writesWhatMinecraftWrites() {
		var random = new Random(118);
		try (var room = new ByteBufferBuilder(1 << 16)) {
			for (int round = 0; round < 20000; round++) {
				var cube = cube(random);
				var pose = pose(random);
				int light = random.nextInt();
				int overlay = random.nextInt();
				int color = random.nextInt();
				var builder = new BufferBuilder(room, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
				cube.compile(pose, builder, light, overlay, color);
				int count = CubeWriter.count(cube.polygons);
				long to = MemoryUtil.nmemAlloc(Math.max(1, count * VERTEX));
				CubeWriter.write(to, cube.polygons, pose, light, overlay, color);
				try (var mesh = builder.build()) {
					assertEquals(mesh == null ? 0 : mesh.drawState().vertexCount(), count);
					for (int i = 0; i < count * VERTEX; i++) {
						if (i % VERTEX != VERTEX - 1) {
							assertEquals(mesh.vertexBuffer().get(i), MemoryUtil.memGetByte(to + i),
									"byte " + i % VERTEX + " in round " + round);
						}
					}
				} finally {
					MemoryUtil.nmemFree(to);
				}
			}
		}
	}

	private static ModelPart.Cube cube(Random random) {
		var sides = EnumSet.noneOf(Direction.class);
		for (var side : Direction.values()) {
			if (random.nextInt(4) > 0) {
				sides.add(side);
			}
		}
		return new ModelPart.Cube(random.nextInt(64), random.nextInt(64), number(random), number(random), number(random),
				random.nextInt(16), random.nextInt(16), random.nextInt(16), random.nextFloat(), random.nextFloat(), random.nextFloat(),
				random.nextBoolean(), 64, 32, sides);
	}

	private static PoseStack.Pose pose(Random random) {
		var pose = new PoseStack();
		for (int i = random.nextInt(4); i >= 0; i--) {
			pose.translate(number(random), number(random), number(random));
			pose.mulPose(new Quaternionf().rotationXYZ(number(random), number(random), number(random)));
			switch (random.nextInt(4)) {
				case 0 -> pose.scale(number(random), number(random), number(random));
				case 1 -> pose.scale(-1, -1, 1);
				case 2 -> pose.scale(0, 1, 1);
				default -> {
				}
			}
		}
		return pose.last();
	}

	private static float number(Random random) {
		return (random.nextFloat() - 0.5F) * 32;
	}
}
