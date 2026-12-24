package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.models.Shapes;
import de.raindancer118.damascium.shading.VertexMarks;
import java.io.Serializable;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.BedRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Closed chests, signs and the like look the same in every frame. They are drawn once to a tape and repeated from there until
 * something about them changes. See docs/PROOF.md, lemma 11, and lemma 20 for banners.
 */
public final class StaticBlockEntities {
	private interface Eye {
		/**
		 * Notes in {@link #LOOK} what the picture follows from until the next tick.
		 * @return false if it is another one every time
		 */
		boolean see(BlockEntity block, BlockState state, int light);
	}

	private interface Render extends Serializable {
		void render(ModelPart part, PoseStack pose, VertexConsumer to, int light, int overlay);
	}

	private interface Colored extends Serializable {
		void render(ModelPart part, PoseStack pose, VertexConsumer to, int light, int overlay, int color);
	}

	private interface Pose extends Serializable {
		void turn(ModelPart part, PoseStack pose);
	}

	/** Not if another mod can move or replace the parts of all models. */
	private static final boolean PARTS_STAY = Cubes.ARE_MINECRAFTS && Stream
			.of(ForeignMixins.name((Render) ModelPart::render), ForeignMixins.name((Colored) ModelPart::render),
					ForeignMixins.name((Pose) ModelPart::translateAndRotate))
			.noneMatch(method -> ForeignMixins.isChanged(ModelPart.class, method));
	private static final Map<Class<?>, Eye> EYES = new IdentityHashMap<>();
	private static final Batches TAPE = new Batches();
	/** Of the block at hand. One for all of them, because hundreds are looked at in every frame. */
	private static final Recording.Look LOOK = new Recording.Look();
	private static PartSink[] sinks = new PartSink[8];
	private static int generation;
	/** Moves on whenever a block may look different from before. */
	private static int moment;
	private static int ticks;
	private static int tasks;
	private static int changes;
	/** Not if another mod decides there what is drawn. */
	private static final boolean SHORT = isMinecrafts(BlockEntityRenderDispatcher.class);

	static {
		learn(ChestRenderer.class, StaticBlockEntities::chest);
		learn(SignRenderer.class, StaticBlockEntities::sign);
		learn(HangingSignRenderer.class, StaticBlockEntities::sign);
		learn(ShulkerBoxRenderer.class, StaticBlockEntities::shulkerBox);
		learn(BedRenderer.class, StaticBlockEntities::bed);
		learn(SkullBlockRenderer.class, StaticBlockEntities::skull);
		learn(DecoratedPotRenderer.class, StaticBlockEntities::pot);
		learn(BannerRenderer.class, StaticBlockEntities::banner);
	}

	private StaticBlockEntities() {}

	private static void learn(Class<?> renderer, Eye eye) {
		if (isMinecrafts(renderer) && PARTS_STAY) {
			EYES.put(renderer, eye);
		}
	}

	/** Another mod may have added something that moves. */
	private static boolean isMinecrafts(Class<?> type) {
		return type == Object.class
				|| !ForeignMixins.isIn(type) && isMinecrafts(type.getSuperclass());
	}

	/** Textures, models or letters are others now, or a pack wants vertices instead of parts. */
	public static void forget() {
		generation++;
	}

	/**
	 * A new frame begins.
	 *
	 * @param tick how many there were
	 * @param change how often blocks or their light changed
	 */
	public static void look(int tick, int change, boolean isAnythingOpen) {
		// Whoever writes on a sign wants to see each letter
		if (tick != ticks || change != changes || TaskCounter.count != tasks || isAnythingOpen) {
			moment++;
			ticks = tick;
			changes = change;
			tasks = TaskCounter.count;
		}
	}

	/**
	 * The short way for a block that cannot have changed since the last look at it. Not for shader packs, nobody says here which block it
	 * is.
	 *
	 * @return false if it has to be looked at
	 */
	public static boolean again(BlockEntity block, Vec3 camera, float partialTick, Batching to) {
		if (!SHORT || ModdedParts.present || !to.damascium$collects()) {
			return false;
		}
		var known = ((Recording.Holder) block).damascium$recording();
		if (known == null || known.look().seen != moment || known.generation() != generation || known.strips() == null) {
			return false;
		}
		var pos = block.getBlockPos();
		return !BlockEntityDistance.shows(known.renderer(), block, camera)
				|| repeat(known, block, partialTick, to, (float) (pos.getX() - camera.x), (float) (pos.getY() - camera.y),
						(float) (pos.getZ() - camera.z));
	}

	/** @return false if the block has to be drawn in the usual way */
	public static <T extends BlockEntity> boolean draw(BlockEntityRenderer<T> renderer, T block, float partialTick, PoseStack pose,
			Batching to, int light, int overlay) {
		var eye = EYES.get(renderer.getClass());
		var place = pose.last().pose();
		if (eye == null || ModdedParts.present || (place.properties() & Matrix4fc.PROPERTY_TRANSLATION) == 0) {
			return false;
		}
		if (!eye.see(block, block.getBlockState(), light)) {
			return false;
		}
		var holder = (Recording.Holder) block;
		var known = holder.damascium$recording();
		if (known == null || known.generation() != generation || !known.look().isLike(LOOK)) {
			known = record(renderer, block, partialTick, light, overlay);
			holder.damascium$remember(known);
		}
		known.look().seen = moment;
		return known.strips() != null && repeat(known, block, partialTick, to, place.m30(), place.m31(), place.m32());
	}

	private static float turn(BlockEntity block, float partialTick) {
		return BannerCloth.turn(block.getBlockPos(), block.getLevel().getGameTime(), partialTick);
	}

	private static <T extends BlockEntity> Recording record(BlockEntityRenderer<T> renderer, T block, float partialTick, int light,
			int overlay) {
		boolean isBanner = block instanceof BannerBlockEntity;
		var strips = isPlain(block) ? strips(renderer, block, partialTick, light, overlay, isBanner) : null;
		var cloth = isBanner && strips != null ? BannerCloth.find(strips, block.getBlockState(), turn(block, partialTick)) : null;
		return new Recording(renderer, LOOK.copy(), isBanner && cloth == null ? null : strips, cloth, generation);
	}

	private static <T extends BlockEntity> Recording.Strip[] strips(BlockEntityRenderer<T> renderer, T block, float partialTick, int light,
			int overlay, boolean isBanner) {
		TAPE.next();
		TAPE.onCloth(isBanner);
		int stamp = VertexMarks.stamp;
		Recording.Strip[] strips = null;
		try {
			renderer.render(block, partialTick, new PoseStack(), TAPE::get, light, overlay);
		} finally {
			TAPE.onCloth(false);
			strips = TAPE.takeAll();
		}
		// Whoever repeats it says what all of it belongs to
		return stamp == VertexMarks.stamp ? strips : null;
	}

	private static boolean repeat(Recording known, BlockEntity block, float partialTick, Batching to, float x, float y, float z) {
		if (known.cloth() != null) {
			known.cloth().wave(turn(block, partialTick));
		}
		return append(known.strips(), to, x, y, z);
	}

	static int generation() {
		return generation;
	}

	/** @return false if some of it cannot go there now, then nothing did */
	static boolean append(Recording.Strip[] strips, Batching to, float x, float y, float z) {
		if (sinks.length < strips.length) {
			sinks = new PartSink[strips.length];
		}
		for (int i = 0; i < strips.length; i++) {
			sinks[i] = to.damascium$sink(strips[i].type(), strips[i].solid());
			if (sinks[i] == null || strips[i].parts().length > 0 && !sinks[i].damascium$takesParts()) {
				return false;
			}
		}
		for (int i = 0; i < strips.length; i++) {
			sinks[i].damascium$append(strips[i], x, y, z);
		}
		return true;
	}

	/** Glowing outlines depend on the distance, and some letters change all the time. */
	private static boolean isPlain(BlockEntity block) {
		return !(block instanceof SignBlockEntity sign) || isPlain(sign.getFrontText()) && isPlain(sign.getBackText());
	}

	private static boolean isPlain(SignText text) {
		return !text.hasGlowingText() && Arrays.stream(text.getMessages(Minecraft.getInstance().isTextFilteringEnabled()))
				.noneMatch(StaticBlockEntities::isChanging);
	}

	private static boolean isChanging(Component line) {
		var found = new boolean[1];
		// What accept returns is not the same for all kinds of text
		line.getVisualOrderText().accept((at, style, letter) -> !(found[0] |= style.isObfuscated()));
		return found[0];
	}

	private static boolean chest(BlockEntity block, BlockState state, int light) {
		if (!isClosed(block)) {
			return false;
		}
		if (!state.hasProperty(ChestBlock.TYPE) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
			return LOOK.set(state, null, null, light);
		}
		// Both halves open together and are as bright as the brighter one
		var other = block.getLevel().getBlockEntity(block.getBlockPos().relative(ChestBlock.getConnectedDirection(state)));
		if (other == null || !isClosed(other) || !other.getBlockState().is(state.getBlock())
				|| other.getBlockState().getValue(ChestBlock.TYPE) != state.getValue(ChestBlock.TYPE).getOpposite()
				|| other.getBlockState().getValue(ChestBlock.FACING) != state.getValue(ChestBlock.FACING)) {
			return false;
		}
		return withOther(state, light, other);
	}

	/** Until the next tick: in between it goes straight from one to the other. */
	static boolean isClosed(Object block) {
		return block instanceof LidBlockEntity lid && lid.getOpenNess(0) == 0 && lid.getOpenNess(1) == 0;
	}

	private static boolean withOther(BlockState state, int light, BlockEntity other) {
		return LOOK.set(state, null, null, light | (long) LevelRenderer.getLightColor(other.getLevel(), other.getBlockPos()) << 32);
	}

	private static boolean bed(BlockEntity block, BlockState state, int light) {
		var other = block.getLevel().getBlockEntity(block.getBlockPos().relative(BedBlock.getConnectedDirection(state)));
		return other != null && other.getBlockState().is(state.getBlock())
				&& other.getBlockState().getValue(BedBlock.PART) != state.getValue(BedBlock.PART)
				&& other.getBlockState().getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && withOther(state, light, other);
	}

	private static boolean sign(BlockEntity block, BlockState state, int light) {
		return block instanceof SignBlockEntity sign
				&& LOOK.set(state, sign.getFrontText(), sign.getBackText(),
						light | (Minecraft.getInstance().isTextFilteringEnabled() ? 1L << 32 : 0));
	}

	private static boolean shulkerBox(BlockEntity block, BlockState state, int light) {
		return block instanceof ShulkerBoxBlockEntity box && box.getProgress(0) == 0 && box.getProgress(1) == 0
				&& LOOK.set(state, box.getColor(), null, light);
	}

	private static boolean skull(BlockEntity block, BlockState state, int light) {
		if (Shapes.headsMove || !(block instanceof SkullBlockEntity skull) || skull.getAnimation(0) != skull.getAnimation(1)
				|| !(state.getBlock() instanceof AbstractSkullBlock kind)
				|| !(kind.getType() instanceof SkullBlock.Types)) {
			// Other kinds have models of other mods
			return false;
		}
		return LOOK.set(state, SkullBlockRenderer.getRenderType(kind.getType(), skull.getOwnerProfile()), null,
				light | (long) Float.floatToIntBits(skull.getAnimation(0)) << 32);
	}

	/** With a pack its vertices are others every time. */
	private static boolean banner(BlockEntity block, BlockState state, int light) {
		return !Batches.plain && block instanceof BannerBlockEntity banner && BannerCloth.isKnown(state)
				&& LOOK.set(state, banner.getPatterns(), banner.getBaseColor(), light);
	}

	private static boolean pot(BlockEntity block, BlockState state, int light) {
		if (!(block instanceof DecoratedPotBlockEntity pot)) {
			return false;
		}
		if (pot.lastWobbleStyle != null) {
			long since = pot.getLevel().getGameTime() - pot.wobbleStartedAtTick;
			if (since >= 0 && since <= pot.lastWobbleStyle.duration) {
				return false;
			}
		}
		return LOOK.set(state, pot.getDecorations(), null, light);
	}
}
