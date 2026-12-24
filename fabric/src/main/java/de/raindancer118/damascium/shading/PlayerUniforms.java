package de.raindancer118.damascium.shading;

import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What a pack may ask about the player: his bars and effects, what he holds and looks at, and what is around his eyes. */
final class PlayerUniforms {
	private static final Minecraft GAME = Minecraft.getInstance();
	private static final float FULL_HUNGER = 20;
	private static final float FULL_ARMOR = 50;
	private static final float TICKS_PER_SECOND = 20;
	/** Packs count the light from 0 to 240. */
	private static final int LIGHT_STEP = 16;
	private static final float MOST_LIGHT = 15 * LIGHT_STEP;
	/** While no block is selected. */
	private static final Vec3 NOWHERE = new Vec3(-256, -256, -256);

	private final WorldUniforms world;
	private final PackIds packIds;
	/** Whether the first hand shines as well if the light is in the other one, as in old versions. */
	private final boolean hasOldHandLight;

	PlayerUniforms(WorldUniforms world, PackIds packIds, boolean hasOldHandLight) {
		this.world = world;
		this.packIds = packIds;
		this.hasOldHandLight = hasOldHandLight;
	}

	void addTo(UniformTable table) {
		table.flag("hideGUI", () -> GAME.options.hideGui);
		table.flag("isRightHanded", () -> GAME.options.mainHand().get() == HumanoidArm.RIGHT);
		table.flag("isSpectator", () -> GAME.gameMode.getPlayerMode() == GameType.SPECTATOR);
		table.flag("is_sneaking", () -> ask(Entity::isCrouching));
		table.flag("is_sprinting", () -> ask(Entity::isSprinting));
		table.flag("is_hurt", () -> ask(player -> player.hurtTime > 0));
		table.flag("is_invisible", () -> ask(Entity::isInvisible));
		table.flag("is_burning", () -> ask(Entity::isOnFire));
		table.flag("is_on_ground", () -> ask(Entity::onGround));
		table.integer("isEyeInWater", PlayerUniforms::fluid);
		table.number("blindness", PlayerUniforms::blindness);
		table.number("darknessFactor", this::darkness);
		table.number("darknessLightFactor", () -> WorldUniforms.darkness);
		table.number("nightVision", this::nightVision);
		table.number("playerMood",
				() -> GAME.getCameraEntity() instanceof LocalPlayer player ? Math.clamp(player.getCurrentMood(), 0, 1) : 0);
		table.number("screenBrightness", () -> GAME.options.gamma().get());
		bar(table, "currentPlayerHealth", player -> player.getHealth() / player.getMaxHealth());
		bar(table, "maxPlayerHealth", LivingEntity::getMaxHealth);
		bar(table, "currentPlayerHunger", player -> player.getFoodData().getFoodLevel() / FULL_HUNGER);
		table.number("maxPlayerHunger", () -> FULL_HUNGER);
		bar(table, "currentPlayerArmor", player -> player.getArmorValue() / FULL_ARMOR);
		table.number("maxPlayerArmor", () -> FULL_ARMOR);
		bar(table, "currentPlayerAir", player -> (float) player.getAirSupply() / player.getMaxAirSupply());
		bar(table, "maxPlayerAir", Entity::getMaxAirSupply);
		table.ints("eyeBrightness", 2, PlayerUniforms::eyeBrightness);
		held(table, "", InteractionHand.MAIN_HAND);
		held(table, "2", InteractionHand.OFF_HAND);
		table.integer("currentSelectedBlockId", () -> {
			var pos = selected();
			return pos == null ? 0 : packIds.block(GAME.level.getBlockState(pos));
		});
		table.vector("currentSelectedBlockPos", () -> {
			var pos = selected();
			return pos == null ? NOWHERE : pos.getCenter().subtract(world.camera());
		});
	}

	/** @return no if there is no player */
	static boolean ask(Predicate<LocalPlayer> question) {
		return GAME.player != null && question.test(GAME.player);
	}

	/** Bars like health only count for players who can lose something, for others they are -1. */
	private static void bar(UniformTable table, String name, ToDoubleFunction<LocalPlayer> value) {
		table.number(name,
				() -> GAME.player == null || !GAME.gameMode.getPlayerMode().isSurvival() ? -1 : value.applyAsDouble(GAME.player));
	}

	/** The block that the player looks at, null for none. */
	private static BlockPos selected() {
		if (!(GAME.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || GAME.options.hideGui) {
			return null;
		}
		var pos = hit.getBlockPos();
		return !GAME.level.getBlockState(pos).isAir() && GAME.level.getWorldBorder().isWithinBounds(pos) ? pos : null;
	}

	private void held(UniformTable table, String end, InteractionHand hand) {
		table.integer("heldItemId" + end, () -> GAME.player == null ? -1 : packIds.item(GAME.player.getItemInHand(hand).getItem()));
		table.integer("heldBlockLightValue" + end, () -> {
			int own = glow(hand);
			return hasOldHandLight && hand == InteractionHand.MAIN_HAND ? Math.max(own, glow(InteractionHand.OFF_HAND)) : own;
		});
		table.floats("heldBlockLightColor" + end, 3, to -> to[0] = to[1] = to[2] = 1);
	}

	private static int glow(InteractionHand hand) {
		return GAME.player != null && GAME.player.getItemInHand(hand).getItem() instanceof BlockItem item
				? item.getBlock().defaultBlockState().getLightEmission()
				: 0;
	}

	static int fluid() {
		return switch (GAME.gameRenderer.getMainCamera().getFluidInCamera()) {
			case WATER -> 1;
			case LAVA -> 2;
			case POWDER_SNOW -> 3;
			case NONE -> 0;
		};
	}

	static float blindness() {
		var effect = GAME.getCameraEntity() instanceof LivingEntity living ? living.getEffect(MobEffects.BLINDNESS) : null;
		if (effect == null) {
			return 0;
		}
		return effect.isInfiniteDuration() ? 1 : Math.clamp(effect.getDuration() / TICKS_PER_SECOND, 0, 1);
	}

	private float darkness() {
		var effect = GAME.getCameraEntity() instanceof LivingEntity living ? living.getEffect(MobEffects.DARKNESS) : null;
		return effect == null ? 0 : effect.getBlendFactor((LivingEntity) GAME.getCameraEntity(), world.partialTick);
	}

	private float nightVision() {
		if (GAME.getCameraEntity() instanceof LivingEntity living && living.hasEffect(MobEffects.NIGHT_VISION)) {
			float strength = GameRenderer.getNightVisionScale(living, world.partialTick);
			if (strength > 0) {
				return Math.min(strength, 1);
			}
		}
		return ask(player -> player.hasEffect(MobEffects.CONDUIT_POWER)) ? Math.clamp(GAME.player.getWaterVision(), 0, 1) : 0;
	}

	static void eyeBrightness(int[] to) {
		var eyes = GAME.getCameraEntity();
		if (eyes == null || GAME.level == null) {
			return;
		}
		var pos = BlockPos.containing(eyes.getX(), eyes.getEyeY(), eyes.getZ());
		to[0] = GAME.level.getBrightness(LightLayer.BLOCK, pos) * LIGHT_STEP;
		to[1] = GAME.level.getBrightness(LightLayer.SKY, pos) * LIGHT_STEP;
	}

	/** The light of the sky where the eyes are, 0 to 1. */
	static float skyAtEyes() {
		var both = new int[2];
		eyeBrightness(both);
		return both[1] / MOST_LIGHT;
	}
}
