package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryUtil;

/** The part of a banner that waves, and all patterns on it. The rest of the tape stays. See docs/PROOF.md, lemma 20. */
final class BannerCloth {
	private static final Quaternionf TURN = new Quaternionf();
	private static final PoseStack.Pose POSE = new PoseStack().last();
	private static final long WRITTEN = MemoryUtil.nmemAllocChecked(4L * VertexPulling.POSE_INTS);

	/** Where it hangs, before it turns. */
	private final PoseStack.Pose hanging;
	private final int[][] tapes;
	/** By tape: the first number of each part that belongs to it. */
	private final int[][] parts;

	private BannerCloth(PoseStack.Pose hanging, int[][] tapes, int[][] parts) {
		this.hanging = hanging;
		this.tapes = tapes;
		this.parts = parts;
	}

	static boolean isKnown(BlockState state) {
		return state.getBlock() instanceof BannerBlock || state.getBlock() instanceof WallBannerBlock;
	}

	/** @return null if this is not what Minecraft's banners look like */
	static BannerCloth find(Recording.Strip[] strips, BlockState state, float turn) {
		var hanging = hanging(state);
		int[] now = new int[VertexPulling.POSE_INTS];
		write(hanging, turn);
		copy(now, 0);
		int[][] tapes = new int[strips.length][];
		int[][] parts = new int[strips.length][];
		boolean isBare = false;
		for (int i = 0; i < strips.length; i++) {
			tapes[i] = strips[i].parts();
			parts[i] = same(tapes[i], now);
			isBare |= !strips[i].solid() && parts[i].length > 0;
			if (strips[i].vertexCount() > 0 || strips[i].solid() && parts[i].length * VertexPulling.PART_INTS != tapes[i].length) {
				return null;
			}
		}
		return isBare ? new BannerCloth(hanging, tapes, parts) : null;
	}

	private static int[] same(int[] tape, int[] pose) {
		var found = new IntArrayList();
		for (int first = 0; first < tape.length; first += VertexPulling.PART_INTS) {
			if (Arrays.equals(tape, first, first + pose.length, pose, 0, pose.length)) {
				found.add(first);
			}
		}
		return found.toIntArray();
	}

	void wave(float turn) {
		write(hanging, turn);
		for (int i = 0; i < tapes.length; i++) {
			for (int first : parts[i]) {
				copy(tapes[i], first);
			}
		}
	}

	private static void write(PoseStack.Pose hanging, float turn) {
		PartBatch.write(turned(hanging, turn), WRITTEN);
	}

	private static void copy(int[] to, int first) {
		MemoryUtil.memIntBuffer(WRITTEN, VertexPulling.POSE_INTS).get(to, first, VertexPulling.POSE_INTS);
	}

	/** The next three are what BannerRenderer.render does. */
	static float turn(BlockPos pos, long gameTime, float partialTick) {
		float way = (Math.floorMod(pos.getX() * 7 + pos.getY() * 9 + pos.getZ() * 13 + gameTime, 100L) + partialTick) / 100.0F;
		return (-0.0125F + 0.01F * Mth.cos((float) Math.PI * 2 * way)) * (float) Math.PI;
	}

	static PoseStack.Pose hanging(BlockState state) {
		var pose = new PoseStack();
		if (state.getBlock() instanceof BannerBlock) {
			pose.translate(0.5F, 0.5F, 0.5F);
			pose.mulPose(Axis.YP.rotationDegrees(-RotationSegment.convertToDegrees(state.getValue(BannerBlock.ROTATION))));
		} else {
			pose.translate(0.5F, -0.16666667F, 0.5F);
			pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(WallBannerBlock.FACING).toYRot()));
			pose.translate(0.0F, -0.3125F, -0.4375F);
		}
		pose.scale(0.6666667F, -0.6666667F, -0.6666667F);
		pose.translate(0, -2, 0);
		return pose.last();
	}

	/** @return the same one every time */
	static PoseStack.Pose turned(PoseStack.Pose hanging, float turn) {
		POSE.pose().set(hanging.pose());
		POSE.normal().set(hanging.normal());
		// The same bits as Minecraft's rotationZYX(0, 0, turn), without the sines of nothing
		TURN.rotationX(turn);
		POSE.pose().rotate(TURN);
		POSE.normal().rotate(TURN);
		return POSE;
	}
}
