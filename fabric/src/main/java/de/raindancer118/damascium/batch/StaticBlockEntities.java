package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Draws closed chests, signs and the like from a {@link Recording}, because they look the same in every frame. {@link BlockEntityLooks}
 * finds out when something about them changes. Lemma 11 of docs/PROOF.md, and lemma 20 for banners.
 */
public final class StaticBlockEntities {
	/** False if another mod decides there what is drawn. */
	private static final boolean IS_DISPATCHER_UNCHANGED = BlockEntityLooks.isUnchanged(BlockEntityRenderDispatcher.class);
	private static final Batches RECORDER = new Batches();
	/** Only used within {@link #append}, and kept for the next call. */
	private static PartSink[] sinks = new PartSink[8];
	private static int generation;
	/** Goes up whenever a block may look different from before. The numbers below are from the last frame. */
	private static int moment;
	private static int lastTick;
	private static int lastTaskCount;
	private static int lastChangeCount;

	private StaticBlockEntities() {}

	/** Has to be called when textures, models or letters change, or when a shader pack wants vertices instead of parts. */
	public static void invalidate() {
		generation++;
	}

	/** @return a number that changes with {@link #invalidate} */
	static int generation() {
		return generation;
	}

	/**
	 * Finds out if anything may have changed since the last frame.
	 *
	 * @param tick how many ticks there were
	 * @param changeCount how often blocks or their light changed
	 * @param isScreenOpen because whoever writes on a sign wants to see each letter
	 */
	public static void beginFrame(int tick, int changeCount, boolean isScreenOpen) {
		if (tick != lastTick || changeCount != lastChangeCount || TaskCounter.count != lastTaskCount || isScreenOpen) {
			moment++;
			lastTick = tick;
			lastChangeCount = changeCount;
			lastTaskCount = TaskCounter.count;
		}
	}

	/**
	 * Draws a block that cannot have changed since the last look at it, without going through Minecraft's dispatcher. Not for shader packs,
	 * because nobody says here which block it is.
	 *
	 * @return false if somebody has to look at the block
	 */
	public static boolean repeatUnchanged(BlockEntity block, Vec3 camera, float partialTick, Batching to) {
		if (!IS_DISPATCHER_UNCHANGED || ModdedParts.present || !to.damascium$collects()) {
			return false;
		}
		var known = ((Recording.Holder) block).damascium$recording();
		if (known == null || known.look().checkedAt != moment || known.generation() != generation || known.strips() == null) {
			return false;
		}
		var pos = block.getBlockPos();
		return !BlockEntityDistance.isVisible(known.renderer(), block, camera)
				|| repeat(known, block, partialTick, to, (float) (pos.getX() - camera.x), (float) (pos.getY() - camera.y),
						(float) (pos.getZ() - camera.z));
	}

	/** @return false if the block has to be drawn in the usual way */
	public static <T extends BlockEntity> boolean draw(BlockEntityRenderer<T> renderer, T block, float partialTick, PoseStack pose,
			Batching to, int light, int overlay) {
		var place = pose.last().pose();
		if (ModdedParts.present || (place.properties() & Matrix4fc.PROPERTY_TRANSLATION) == 0) {
			return false;
		}
		var look = BlockEntityLooks.of(renderer, block, light);
		if (look == null) {
			return false;
		}
		var holder = (Recording.Holder) block;
		var known = holder.damascium$recording();
		if (known == null || known.generation() != generation || !known.look().isLike(look)) {
			known = record(renderer, block, look.copy(), partialTick, light, overlay);
			holder.damascium$setRecording(known);
		}
		known.look().checkedAt = moment;
		return known.strips() != null && repeat(known, block, partialTick, to, place.m30(), place.m31(), place.m32());
	}

	private static <T extends BlockEntity> Recording record(BlockEntityRenderer<T> renderer, T block, Recording.Look look,
			float partialTick, int light, int overlay) {
		if (!isRepeatable(block)) {
			return new Recording(renderer, look, null, null, generation);
		}
		boolean isBanner = block instanceof BannerBlockEntity;
		var strips = recordStrips(renderer, block, partialTick, light, overlay, isBanner);
		if (!isBanner || strips == null) {
			return new Recording(renderer, look, strips, null, generation);
		}
		var cloth = BannerCloth.find(strips, block.getBlockState(), clothAngle(block, partialTick));
		return new Recording(renderer, look, cloth == null ? null : strips, cloth, generation);
	}

	/** @return null if it cannot be repeated */
	private static <T extends BlockEntity> Recording.Strip[] recordStrips(BlockEntityRenderer<T> renderer, T block, float partialTick,
			int light, int overlay, boolean isBanner) {
		RECORDER.next();
		RECORDER.setOnCloth(isBanner);
		int stamp = VertexMarks.stamp;
		Recording.Strip[] strips = null;
		try {
			renderer.render(block, partialTick, new PoseStack(), RECORDER::getBuffer, light, overlay);
		} finally {
			RECORDER.setOnCloth(false);
			strips = RECORDER.record();
		}
		// Marks for a shader pack say what the vertices belong to, and whoever repeats them sets its own
		return stamp == VertexMarks.stamp ? strips : null;
	}

	private static float clothAngle(BlockEntity block, float partialTick) {
		return BannerCloth.angle(block.getBlockPos(), block.getLevel().getGameTime(), partialTick);
	}

	/** Glowing outlines depend on the distance, and some letters change all the time. */
	private static boolean isRepeatable(BlockEntity block) {
		return !(block instanceof SignBlockEntity sign) || isRepeatable(sign.getFrontText()) && isRepeatable(sign.getBackText());
	}

	private static boolean isRepeatable(SignText text) {
		return !text.hasGlowingText() && Arrays.stream(text.getMessages(Minecraft.getInstance().isTextFilteringEnabled()))
				.noneMatch(StaticBlockEntities::isObfuscated);
	}

	private static boolean isObfuscated(Component line) {
		var found = new boolean[1];
		// Not what accept returns, because that is not the same for all kinds of text
		line.getVisualOrderText().accept((index, style, codePoint) -> {
			found[0] |= style.isObfuscated();
			return !found[0];
		});
		return found[0];
	}

	private static boolean repeat(Recording known, BlockEntity block, float partialTick, Batching to, float x, float y, float z) {
		if (known.cloth() != null) {
			known.cloth().wave(clothAngle(block, partialTick));
		}
		return append(known.strips(), to, x, y, z);
	}

	/** @return false if some of it cannot go there now. Then nothing did. */
	static boolean append(Recording.Strip[] strips, Batching to, float x, float y, float z) {
		if (sinks.length < strips.length) {
			sinks = new PartSink[strips.length];
		}
		for (int i = 0; i < strips.length; i++) {
			sinks[i] = to.damascium$sink(strips[i].type(), strips[i].solid());
			if (sinks[i] == null || strips[i].parts().length > 0 && !sinks[i].damascium$canAddParts()) {
				return false;
			}
		}
		for (int i = 0; i < strips.length; i++) {
			sinks[i].damascium$append(strips[i], x, y, z);
		}
		return true;
	}
}
