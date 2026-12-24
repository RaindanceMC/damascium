package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;
import java.util.function.IntUnaryOperator;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BuiltInModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class ItemFramesTest {
	private final RenderType type = RenderType.solid();
	private static final int LIGHT = 0xF000A0;

	private final Random random = new Random(118);
	private final ItemFrames.Tape[] tapes = new ItemFrames.Tape[2];
	private final Batches ours = new Batches();
	private final Batches theirs = new Batches();
	private int drawn;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void plain() {
		Batches.isPlain = true;
	}

	@AfterEach
	void usual() {
		Batches.isPlain = false;
		StaticBlockEntities.invalidate();
	}

	private BakedQuad quad(int tint) {
		var corners = new int[32];
		for (int i = 0; i < 4; i++) {
			for (int axis = 0; axis < 3; axis++) {
				corners[8 * i + axis] = Float.floatToIntBits(random.nextInt(17) / 16F);
			}
			corners[8 * i + 3] = random.nextInt() | 0xFF000000;
			corners[8 * i + 4] = Float.floatToIntBits(random.nextFloat());
			corners[8 * i + 5] = Float.floatToIntBits(random.nextFloat());
		}
		return new BakedQuad(corners, tint, Direction.getRandom(RandomSource.create(random.nextLong())), null, true);
	}

	private BakedModel model() {
		var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		for (var side : Direction.values()) {
			sides.put(side, List.of(quad(-1), quad(random.nextInt(3) - 1)));
		}
		return new SimpleBakedModel(new ArrayList<>(List.of(quad(0), quad(-1), quad(1))), sides, true, true, false, null,
				ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
	}

	private PoseStack hung(int turn) {
		var pose = new PoseStack();
		pose.translate(random.nextDouble() * 128 - 64, random.nextDouble() * 128 - 64, random.nextDouble() * 128 - 64);
		pose.mulPose(Axis.YP.rotationDegrees(90));
		pose.mulPose(Axis.ZP.rotationDegrees(turn * 45));
		pose.scale(0.5F, 0.5F, 0.5F);
		return pose;
	}

	private void write(BakedModel model, IntUnaryOperator colors, PoseStack pose, MultiBufferSource buffers) {
		drawn++;
		pose.pushPose();
		pose.translate(-0.5F, -0.5F, -0.5F);
		for (int side = 0; side < 7; side++) {
			for (var quad : model.getQuads(null, side == 6 ? null : Direction.from3DDataValue(side), RandomSource.create(42))) {
				int color = quad.isTinted() ? colors.applyAsInt(quad.getTintIndex()) : -1;
				buffers.getBuffer(type).putBulkData(pose.last(), quad, (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
						(color & 255) / 255F, 1, LIGHT, 0);
			}
		}
		pose.popPose();
	}

	/** @return whether it was written anew, after comparing every vertex */
	private boolean isWritten(BakedModel model, Object kind, long light, IntUnaryOperator colors, PoseStack pose) {
		drawn = 0;
		ours.next();
		assertTrue(ItemFrames.repeat(() -> tapes, 0, model, kind, light, colors, pose.last(), new StaticBlockEntitiesTest.Collecting(ours),
				(here, buffers) -> write(model, colors, here, buffers)));
		boolean isWritten = drawn > 0;
		theirs.next();
		write(model, colors, pose, theirs::getBuffer);
		try (var repeated = ((BufferBuilder) ours.getBuffer(type)).buildOrThrow();
				var written = ((BufferBuilder) theirs.getBuffer(type)).buildOrThrow()) {
			assertEquals(written.drawState(), repeated.drawState());
			var expected = MemoryUtil.memAddress(written.vertexBuffer());
			var actual = MemoryUtil.memAddress(repeated.vertexBuffer());
			int size = written.drawState().format().getVertexSize();
			for (int at = 0; at < size * written.drawState().vertexCount(); at += 4) {
				if (at % size < 12) {
					assertEquals(MemoryUtil.memGetFloat(expected + at), MemoryUtil.memGetFloat(actual + at), 0x1p-16F);
				} else {
					// Behind the three bytes of the normal is one that nobody writes
					int mask = at % size == size - 4 ? 0xFFFFFF : -1;
					assertEquals(MemoryUtil.memGetInt(expected + at) & mask, MemoryUtil.memGetInt(actual + at) & mask);
				}
			}
		}
		ours.clear();
		theirs.clear();
		return isWritten;
	}

	@Test
	void repeatsWhatMinecraftWrites() {
		for (int round = 0; round < 50; round++) {
			var model = model();
			int turn = random.nextInt(8);
			assertTrue(isWritten(model, "stick", LIGHT, tint -> 0x123456 * tint, hung(turn)));
			for (int i = 0; i < 5; i++) {
				assertFalse(isWritten(model, "stick", LIGHT, tint -> 0x123456 * tint, hung(turn)));
			}
		}
	}

	@Test
	void writesAnewWhatChanged() {
		var model = model();
		IntUnaryOperator colors = tint -> tint;
		assertTrue(isWritten(model, "stick", LIGHT, colors, hung(0)));
		assertTrue(isWritten(model(), "stick", LIGHT, colors, hung(0)));
		assertTrue(isWritten(model, "stick", LIGHT, colors, hung(0)));
		assertTrue(isWritten(model, "stick", LIGHT, colors, hung(1)));
		assertTrue(isWritten(model, "stick", LIGHT, tint -> tint + 5, hung(1)));
		assertTrue(isWritten(model, "stone", LIGHT, tint -> tint + 5, hung(1)));
		assertTrue(isWritten(model, "stone", LIGHT | 1L << 32, tint -> tint + 5, hung(1)));
		StaticBlockEntities.invalidate();
		assertTrue(isWritten(model, "stone", LIGHT | 1L << 32, tint -> tint + 5, hung(1)));
		assertFalse(isWritten(model, "stone", LIGHT | 1L << 32, tint -> tint + 5, hung(1)));
	}

	/** Models of other mods may be others in every picture. */
	@Test
	void leavesOtherModelsAlone() {
		var strange = new BuiltInModel(ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY, null, true);
		assertFalse(ItemFrames.repeat(() -> tapes, 0, strange, null, LIGHT, null, hung(0).last(),
				new StaticBlockEntitiesTest.Collecting(ours), (here, buffers) -> drawn++));
		assertEquals(0, drawn);
	}
}
