package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import java.util.stream.Stream;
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
 * Records the vertices of item frames and of what is in them, and repeats them until something about them changes, because they look the
 * same in nearly every picture. Lemma 34 of docs/PROOF.md.
 */
public final class ItemFrames {
	/** Implemented by {@code ItemFrame}. */
	public interface Holder {
		/** @return two places, one for the frame and one for the item */
		Tape[] damascium$tapes();
	}

	/** Draws in Minecraft's way. */
	public interface Drawing {
		void draw(PoseStack pose, MultiBufferSource buffers);
	}

	/** The vertices as seen from the place of the frame, and everything they follow from. */
	public static final class Tape {
		private final BakedModel model;
		private final Object kind;
		private final long light;
		private final Matrix3f rotation;
		private final Matrix3f normal;
		/** What the quads ask a colour for, and the colours they got. */
		private final int[] tintIndices;
		private final int[] colors;
		private final int generation = StaticBlockEntities.generation();
		/** Null if the model has to be drawn in the usual way. */
		private final Recording.Strip[] strips;

		private Tape(BakedModel model, Object kind, long light, PoseStack.Pose pose, int[] tintIndices, int[] colors,
				Recording.Strip[] strips) {
			this.model = model;
			this.kind = kind;
			this.light = light;
			rotation = new Matrix3f(pose.pose());
			normal = new Matrix3f(pose.normal());
			this.tintIndices = tintIndices;
			this.colors = colors;
			this.strips = strips;
		}

		private boolean fits(BakedModel model, Object kind, long light, PoseStack.Pose pose, IntUnaryOperator colors) {
			if (this.model != model || this.kind != kind || this.light != light || generation != StaticBlockEntities.generation()
					|| !hasSameRotation(pose.pose()) || !normal.equals(pose.normal())) {
				return false;
			}
			for (int i = 0; i < tintIndices.length; i++) {
				if (this.colors[i] != colors.applyAsInt(tintIndices[i])) {
					return false;
				}
			}
			return true;
		}

		private boolean hasSameRotation(Matrix4f pose) {
			return rotation.m00 == pose.m00() && rotation.m01 == pose.m01() && rotation.m02 == pose.m02()
					&& rotation.m10 == pose.m10() && rotation.m11 == pose.m11() && rotation.m12 == pose.m12()
					&& rotation.m20 == pose.m20() && rotation.m21 == pose.m21() && rotation.m22 == pose.m22();
		}
	}

	/** Looked at only once there are frames, when all mixins are applied. */
	private static final class Participants {
		private static final boolean ARE_UNCHANGED = areUnchanged(ItemRenderer.class, ModelBlockRenderer.class, SimpleBakedModel.class);
	}

	private static final long SHINES_BIT = 1L << 32;
	private static final long FABULOUS_BIT = 1L << 33;
	/** The seed that Minecraft uses for the quads of items. */
	private static final long QUAD_SEED = 42;
	private static final int[] NOTHING = {};
	private static final Batches RECORDER = new Batches();

	private ItemFrames() {}

	/** @return false if another mod has a mixin in one of the classes */
	public static boolean areUnchanged(Class<?>... types) {
		return Arrays.stream(types).noneMatch(ForeignMixins::isIn);
	}

	/**
	 * Draws a model from its tape, which is written first if it is missing or does not fit any longer.
	 *
	 * @param which of the tapes
	 * @param kind what else the picture follows from, compared by identity
	 * @param colors for the quads that ask for one, or null if they get none
	 * @return false if it has to be drawn in the usual way
	 */
	public static boolean draw(Holder holder, int which, BakedModel model, Object kind, boolean shines, int light, IntUnaryOperator colors,
			PoseStack.Pose pose, MultiBufferSource buffers, Drawing drawing) {
		if (!Participants.ARE_UNCHANGED) {
			return false;
		}
		long lightAndFlags = light & 0xFFFFFFFFL | (shines ? SHINES_BIT : 0) | (Minecraft.useShaderTransparency() ? FABULOUS_BIT : 0);
		return repeat(holder, which, model, kind, lightAndFlags, colors, pose, Batching.of(buffers), drawing);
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
			var tintIndices = colors == null ? NOTHING : tintIndices(model);
			var currentColors = colors == null ? NOTHING : Arrays.stream(tintIndices).map(colors).toArray();
			tape = new Tape(model, kind, light, pose, tintIndices, currentColors, record(pose, drawing));
			tapes[which] = tape;
		}
		return tape.strips != null && StaticBlockEntities.append(tape.strips, to, place.m30(), place.m31(), place.m32());
	}

	private static int[] tintIndices(BakedModel model) {
		var random = RandomSource.create();
		// Null stands for the quads that belong to no side
		return Stream.concat(Arrays.stream(Direction.values()), Stream.of((Direction) null)).flatMap(side -> {
			random.setSeed(QUAD_SEED);
			return model.getQuads(null, side, random).stream();
		}).filter(BakedQuad::isTinted).mapToInt(BakedQuad::getTintIndex).distinct().toArray();
	}

	/** @return null if it cannot be repeated */
	private static Recording.Strip[] record(PoseStack.Pose pose, Drawing drawing) {
		var atOrigin = new PoseStack();
		atOrigin.last().pose().set(pose.pose()).setTranslation(0, 0, 0);
		atOrigin.last().normal().set(pose.normal());
		int stamp = VertexMarks.stamp;
		Recording.Strip[] strips = null;
		RECORDER.next();
		try {
			drawing.draw(atOrigin, RECORDER::getBuffer);
		} finally {
			strips = RECORDER.record();
		}
		// Marks for a shader pack say what the vertices belong to, and whoever repeats them sets its own
		return stamp == VertexMarks.stamp ? strips : null;
	}
}
