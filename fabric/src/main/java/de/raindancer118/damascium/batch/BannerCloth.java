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

/**
 * The part of a recorded banner that waves, and all patterns on it. Before each repetition it gets the pose of the moment, everything else
 * in the {@link Recording} stays. Lemma 20 of docs/PROOF.md.
 */
final class BannerCloth {
	/** All three are written anew for every banner. Only for the render thread. */
	private static final Quaternionf ROTATION = new Quaternionf();
	private static final PoseStack.Pose TURNED = new PoseStack().last();
	private static final long POSE_MEMORY = MemoryUtil.nmemAllocChecked(4L * VertexPulling.POSE_INTS);

	/** Where the cloth hangs, before it turns. */
	private final PoseStack.Pose hangingPose;
	/** The parts of each strip, as {@link PartBatch} writes them. */
	private final int[][] strips;
	/** By strip: the index of the first number of each part that belongs to the cloth. */
	private final int[][] clothParts;

	private BannerCloth(PoseStack.Pose hangingPose, int[][] strips, int[][] clothParts) {
		this.hangingPose = hangingPose;
		this.strips = strips;
		this.clothParts = clothParts;
	}

	static boolean isBanner(BlockState state) {
		return state.getBlock() instanceof BannerBlock || state.getBlock() instanceof WallBannerBlock;
	}

	/**
	 * @param strips what the banner has just drawn
	 * @param angle that the cloth had meanwhile
	 * @return null if this is not what Minecraft's banners look like
	 */
	static BannerCloth find(Recording.Strip[] strips, BlockState state, float angle) {
		var hangingPose = hangingPose(state);
		var current = new int[VertexPulling.POSE_INTS];
		writePose(hangingPose, angle);
		copyPose(current, 0);
		var parts = new int[strips.length][];
		var clothParts = new int[strips.length][];
		boolean hasBareCloth = false;
		for (int i = 0; i < strips.length; i++) {
			parts[i] = strips[i].parts();
			clothParts[i] = findParts(parts[i], current);
			hasBareCloth |= !strips[i].solid() && clothParts[i].length > 0;
			boolean hasOtherPatterns = strips[i].solid() && clothParts[i].length * VertexPulling.PART_INTS != parts[i].length;
			if (strips[i].vertexCount() > 0 || hasOtherPatterns) {
				return null;
			}
		}
		return hasBareCloth ? new BannerCloth(hangingPose, parts, clothParts) : null;
	}

	private static int[] findParts(int[] parts, int[] pose) {
		var found = new IntArrayList();
		for (int first = 0; first < parts.length; first += VertexPulling.PART_INTS) {
			if (Arrays.equals(parts, first, first + pose.length, pose, 0, pose.length)) {
				found.add(first);
			}
		}
		return found.toIntArray();
	}

	/** Turns the recorded cloth to this angle. */
	void wave(float angle) {
		writePose(hangingPose, angle);
		for (int i = 0; i < strips.length; i++) {
			for (int first : clothParts[i]) {
				copyPose(strips[i], first);
			}
		}
	}

	private static void writePose(PoseStack.Pose hangingPose, float angle) {
		PartBatch.writePose(turnedPose(hangingPose, angle), POSE_MEMORY);
	}

	private static void copyPose(int[] to, int first) {
		MemoryUtil.memIntBuffer(POSE_MEMORY, VertexPulling.POSE_INTS).get(to, first, VertexPulling.POSE_INTS);
	}

	/** Calculates like {@code BannerRenderer.render}, as do the two methods below. */
	static float angle(BlockPos pos, long gameTime, float partialTick) {
		float phase = (Math.floorMod(pos.getX() * 7 + pos.getY() * 9 + pos.getZ() * 13 + gameTime, 100L) + partialTick) / 100.0F;
		return (-0.0125F + 0.01F * Mth.cos((float) Math.PI * 2 * phase)) * (float) Math.PI;
	}

	static PoseStack.Pose hangingPose(BlockState state) {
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

	/** @return the same object every time */
	static PoseStack.Pose turnedPose(PoseStack.Pose hangingPose, float angle) {
		TURNED.pose().set(hangingPose.pose());
		TURNED.normal().set(hangingPose.normal());
		// The same bits as Minecraft's rotationZYX(0, 0, angle), without the sines of nothing
		ROTATION.rotationX(angle);
		TURNED.pose().rotate(ROTATION);
		TURNED.normal().rotate(ROTATION);
		return TURNED;
	}
}
