package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Item frames and what is in them look the same in every picture, so they are written once and repeated from there. See docs/PROOF.md,
 * lemma 34.
 */
public final class ItemFrames {
	/** Whatever can remember them: one for the frame, one for the item. */
	public interface Holder {
		Tape[] damascium$tapes();
	}

	public interface Drawing {
		void draw(PoseStack pose, MultiBufferSource buffers);
	}

	/** The vertices as seen from the place of the frame, and everything they follow from. */
	public static final class Tape {
		private final BakedModel model;
		private final Object kind;
		private final long light;
		private final Matrix3f turn;
		private final Matrix3f normal;
		private final int[] tints;
		private final int[] colors;
		private final int generation;
		private final Recording.Strip[] strips;

		private Tape(BakedModel model, Object kind, long light, PoseStack.Pose pose, int[] tints, int[] colors, Recording.Strip[] strips) {
			this.model = model;
			this.kind = kind;
			this.light = light;
			turn = new Matrix3f(pose.pose());
			normal = new Matrix3f(pose.normal());
			this.tints = tints;
			this.colors = colors;
			this.strips = strips;
			generation = StaticBlockEntities.generation();
		}

		private boolean fits(BakedModel model, Object kind, long light, PoseStack.Pose pose, IntUnaryOperator colors) {
			if (this.model != model || this.kind != kind || this.light != light || generation != StaticBlockEntities.generation()
					|| !isTurnedLike(pose.pose()) || !normal.equals(pose.normal())) {
				return false;
			}
			for (int i = 0; i < tints.length; i++) {
				if (this.colors[i] != colors.applyAsInt(tints[i])) {
					return false;
				}
			}
			return true;
		}

		private boolean isTurnedLike(Matrix4f pose) {
			return turn.m00 == pose.m00() && turn.m01 == pose.m01() && turn.m02 == pose.m02() && turn.m10 == pose.m10()
					&& turn.m11 == pose.m11() && turn.m12 == pose.m12()
					&& turn.m20 == pose.m20() && turn.m21 == pose.m21() && turn.m22 == pose.m22();
		}
	}

	private static final Batches TAPE = new Batches();

	private ItemFrames() {}

	/** @return false if another mod has a say in how the models are written */
	public static boolean areMinecrafts(Class<?>... types) {
		return Arrays.stream(types).noneMatch(ForeignMixins::isIn);
	}

	/** Only asked once there are frames, when all mixins are done. */
	private static final class Items {
		private static final boolean STAY = areMinecrafts(ItemRenderer.class, ModelBlockRenderer.class, SimpleBakedModel.class);
	}

	/**
	 * @param which of the tapes
	 * @param kind what else the picture follows from, compared by identity
	 * @param colors for the quads that ask for one, or null if they get none
	 * @return false if it has to be drawn in the usual way
	 */
	public static boolean draw(Holder holder, int which, BakedModel model, Object kind, boolean shines, int light, IntUnaryOperator colors,
			PoseStack.Pose pose, MultiBufferSource buffers, Drawing drawing) {
		return Items.STAY && repeat(holder, which, model, kind,
				light & 0xFFFFFFFFL | (shines ? 1L << 32 : 0) | (Minecraft.useShaderTransparency() ? 1L << 33 : 0), colors, pose,
				Batching.of(buffers), drawing);
	}

	static boolean repeat(Holder holder, int which, BakedModel model, Object kind, long light, IntUnaryOperator colors, PoseStack.Pose pose,
			Batching to, Drawing drawing) {
		var place = pose.pose();
		if (!to.damascium$collects() || model.getClass() != SimpleBakedModel.class
				|| (place.properties() & Matrix4fc.PROPERTY_AFFINE) == 0) {
			return false;
		}
		var tapes = holder.damascium$tapes();
		var tape = tapes[which];
		if (tape == null || !tape.fits(model, kind, light, pose, colors)) {
			var tints = colors == null ? new int[0] : tints(model);
			tapes[which] = tape = new Tape(model, kind, light, pose, tints,
					Arrays.stream(tints).map(colors == null ? tint -> tint : colors).toArray(), strips(pose, drawing));
		}
		return tape.strips != null && StaticBlockEntities.append(tape.strips, to, place.m30(), place.m31(), place.m32());
	}

	private static int[] tints(BakedModel model) {
		var tints = java.util.stream.IntStream.builder();
		var random = RandomSource.create();
		for (int side = 0; side <= Direction.values().length; side++) {
			random.setSeed(42);
			model.getQuads(null, side == Direction.values().length ? null : Direction.from3DDataValue(side), random).stream()
					.filter(BakedQuad::isTinted).forEach(quad -> tints.add(quad.getTintIndex()));
		}
		return tints.build().distinct().toArray();
	}

	private static Recording.Strip[] strips(PoseStack.Pose pose, Drawing drawing) {
		var here = new PoseStack();
		here.last().pose().set(pose.pose()).setTranslation(0, 0, 0);
		here.last().normal().set(pose.normal());
		int stamp = VertexMarks.stamp;
		Recording.Strip[] strips = null;
		TAPE.next();
		try {
			drawing.draw(here, TAPE::get);
		} finally {
			strips = TAPE.takeAll();
		}
		return stamp == VertexMarks.stamp ? strips : null;
	}
}
