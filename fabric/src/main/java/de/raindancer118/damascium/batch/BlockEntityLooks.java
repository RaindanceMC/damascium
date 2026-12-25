package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.effects.Sway;
import de.raindancer118.damascium.models.PackModels;
import java.io.Serializable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.BedRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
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
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Knows for each kind of block entity what its picture follows from, by what the renderer of Minecraft reads. Everything that is not listed
 * here, or that moves at the moment, is drawn anew in every frame. Lemma 11 of docs/PROOF.md.
 */
final class BlockEntityLooks {
	/** Knows what the renderer of one kind of block entity reads. */
	private interface Observer {
		/**
		 * Notes in {@link #LOOK} what the picture follows from until the next tick.
		 *
		 * @return false if the picture changes from frame to frame
		 */
		boolean observe(BlockEntity block, BlockState state, int light);
	}

	/** Only there to get the name of a method, which differs between the loaders. The same goes for the next two. */
	private interface RenderMethod extends Serializable {
		void render(ModelPart part, PoseStack pose, VertexConsumer to, int light, int overlay);
	}

	private interface ColoredRenderMethod extends Serializable {
		void render(ModelPart part, PoseStack pose, VertexConsumer to, int light, int overlay, int color);
	}

	private interface PoseMethod extends Serializable {
		void apply(ModelPart part, PoseStack pose);
	}

	/** False if another mod can move or replace the parts of all models. */
	private static final boolean ARE_PARTS_UNCHANGED = Cubes.ARE_UNCHANGED && Stream
			.of(ForeignMixins.name((RenderMethod) ModelPart::render), ForeignMixins.name((ColoredRenderMethod) ModelPart::render),
					ForeignMixins.name((PoseMethod) ModelPart::translateAndRotate))
			.noneMatch(method -> ForeignMixins.isChanged(ModelPart.class, method));
	private static final Map<Class<?>, Observer> OBSERVERS = new IdentityHashMap<>();
	/** The same object for all blocks, because hundreds are looked at in every frame. */
	private static final Recording.Look LOOK = new Recording.Look();

	static {
		register(ChestRenderer.class, BlockEntityLooks::observeChest);
		register(SignRenderer.class, BlockEntityLooks::observeSign);
		register(HangingSignRenderer.class, BlockEntityLooks::observeSign);
		register(ShulkerBoxRenderer.class, BlockEntityLooks::observeShulkerBox);
		register(BedRenderer.class, BlockEntityLooks::observeBed);
		register(SkullBlockRenderer.class, BlockEntityLooks::observeSkull);
		register(DecoratedPotRenderer.class, BlockEntityLooks::observePot);
		register(BannerRenderer.class, BlockEntityLooks::observeBanner);
	}

	private BlockEntityLooks() {}

	private static void register(Class<?> renderer, Observer observer) {
		if (isUnchanged(renderer) && ARE_PARTS_UNCHANGED) {
			OBSERVERS.put(renderer, observer);
		}
	}

	/** @return false if another mod has a mixin in the class or one above, which may add something that moves */
	static boolean isUnchanged(Class<?> type) {
		return type == Object.class || !ForeignMixins.isIn(type) && isUnchanged(type.getSuperclass());
	}

	/** @return what the picture follows from, only valid until the next call. Null if the block has to be drawn in the usual way. */
	static Recording.Look of(BlockEntityRenderer<?> renderer, BlockEntity block, int light) {
		var observer = OBSERVERS.get(renderer.getClass());
		return observer != null && observer.observe(block, block.getBlockState(), light) ? LOOK : null;
	}

	private static boolean observeChest(BlockEntity block, BlockState state, int light) {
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
		return setWithOther(state, light, other);
	}

	/** @return whether it stays closed until the next tick, because a lid goes straight from one position to the next in between */
	static boolean isClosed(Object block) {
		return block instanceof LidBlockEntity lid && lid.getOpenNess(0) == 0 && lid.getOpenNess(1) == 0;
	}

	private static boolean observeBed(BlockEntity block, BlockState state, int light) {
		var other = block.getLevel().getBlockEntity(block.getBlockPos().relative(BedBlock.getConnectedDirection(state)));
		return other != null && other.getBlockState().is(state.getBlock())
				&& other.getBlockState().getValue(BedBlock.PART) != state.getValue(BedBlock.PART)
				&& other.getBlockState().getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && setWithOther(state, light, other);
	}

	/** @param other the other half, whose light counts too */
	private static boolean setWithOther(BlockState state, int light, BlockEntity other) {
		return LOOK.set(state, null, null, light | (long) LevelRenderer.getLightColor(other.getLevel(), other.getBlockPos()) << 32);
	}

	private static boolean observeSign(BlockEntity block, BlockState state, int light) {
		return block instanceof SignBlockEntity sign && !Sway.moves(block)
				&& LOOK.set(state, sign.getFrontText(), sign.getBackText(),
						light | (Minecraft.getInstance().isTextFilteringEnabled() ? 1L << 32 : 0));
	}

	private static boolean observeShulkerBox(BlockEntity block, BlockState state, int light) {
		return block instanceof ShulkerBoxBlockEntity box && box.getProgress(0) == 0 && box.getProgress(1) == 0
				&& LOOK.set(state, box.getColor(), null, light);
	}

	private static boolean observeSkull(BlockEntity block, BlockState state, int light) {
		// Kinds that Minecraft does not have come with models of other mods
		if (PackModels.headsMove || !(block instanceof SkullBlockEntity skull) || skull.getAnimation(0) != skull.getAnimation(1)
				|| !(state.getBlock() instanceof AbstractSkullBlock kind) || !(kind.getType() instanceof SkullBlock.Types)) {
			return false;
		}
		return LOOK.set(state, SkullBlockRenderer.getRenderType(kind.getType(), skull.getOwnerProfile()), null,
				light | (long) Float.floatToIntBits(skull.getAnimation(0)) << 32);
	}

	/** With a shader pack the vertices of the cloth are others every time. */
	private static boolean observeBanner(BlockEntity block, BlockState state, int light) {
		return !Batches.isPlain && block instanceof BannerBlockEntity banner && BannerCloth.isBanner(state)
				&& LOOK.set(state, banner.getPatterns(), banner.getBaseColor(), light);
	}

	private static boolean observePot(BlockEntity block, BlockState state, int light) {
		return block instanceof DecoratedPotBlockEntity pot && !isWobbling(pot) && LOOK.set(state, pot.getDecorations(), null, light);
	}

	private static boolean isWobbling(DecoratedPotBlockEntity pot) {
		if (pot.lastWobbleStyle == null) {
			return false;
		}
		long since = pot.getLevel().getGameTime() - pot.wobbleStartedAtTick;
		return since >= 0 && since <= pot.lastWobbleStyle.duration;
	}
}
