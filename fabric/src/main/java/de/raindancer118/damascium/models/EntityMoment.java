package de.raindancer118.damascium.models;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;

/**
 * What expressions can ask for about the entity that is about to be drawn. Each public method without parameters is one of their names,
 * with capitals instead of underscores. They get called only if a pack uses them, at most a few times per entity.
 */
public final class EntityMoment {
	/** The numbers 1 to 11 all go into it, so whatever repeats in one of them does not jump when it starts over. */
	private static final int ROUND = 27720;
	private static final int TICKS_PER_DAY = 24000;
	private static final float TICKS_PER_SECOND = 20;

	// The frame
	static int frame;
	/** Since the last frame, 0 while the game pauses. */
	private static float seconds;
	/** How far the frame is between two ticks, 0 to 1. */
	private static float partial;
	/** In ticks. */
	private static double time;
	private static double playerX;
	private static double playerY;
	private static double playerZ;

	/** What is drawn, null for blocks. */
	static Entity entity;
	static Memory memory;
	static float limbSwing;
	static float limbSpeed;
	static float age;
	static float headYaw;
	static float headPitch;
	/** How far the arm has swung, 0 to 1. */
	static float swing;
	/** The number of the rule that chose the model. */
	static int rule;
	static boolean onShoulder;
	/** How far the entity is between two ticks, 0 to 1. */
	private static float between;

	private EntityMoment() {}

	/** A new frame begins. */
	static void begin(Minecraft game) {
		frame = (frame + 1) % ROUND;
		var timer = game.getTimer();
		seconds = game.isPaused() ? 0 : timer.getRealtimeDeltaTicks() / TICKS_PER_SECOND;
		partial = timer.getGameTimeDeltaPartialTick(false);
		time = game.level == null ? 0 : game.level.getGameTime() % ROUND + (double) partial;
		var player = game.player;
		if (player != null) {
			playerX = Mth.lerp(partial, player.xo, player.getX());
			playerY = Mth.lerp(partial, player.yo, player.getY());
			playerZ = Mth.lerp(partial, player.zo, player.getZ());
		}
	}

	/** Another entity is about to be drawn. The numbers are those that Minecraft gives to its model. */
	static void set(Entity entity, float limbSwing, float limbSpeed, float age, float headYaw, float headPitch, float swing) {
		EntityMoment.entity = entity;
		EntityMoment.limbSwing = limbSwing;
		EntityMoment.limbSpeed = limbSpeed;
		EntityMoment.age = age;
		EntityMoment.headYaw = headYaw;
		EntityMoment.headPitch = headPitch;
		EntityMoment.swing = swing;
		if (entity instanceof LivingEntity) {
			// Chickens, wolves, parrots and squids have the angle of something there instead
			float part = age - entity.tickCount;
			between = part >= 0 && part <= 1 ? part : partial;
			EntityMoment.age = entity.tickCount + between;
		} else {
			between = partial;
		}
	}

	/** @return null if it is something else */
	private static LivingEntity living() {
		return entity instanceof LivingEntity living ? living : null;
	}

	private static Level level() {
		return entity == null ? Minecraft.getInstance().level : entity.level();
	}

	/** @return from -pi to pi */
	private static double radians(float degrees) {
		return Mth.wrapDegrees(degrees) * (Math.PI / 180);
	}

	public static double time() {
		return time;
	}

	public static double dayTime() {
		var level = level();
		return level == null ? 0 : level.getDayTime() % TICKS_PER_DAY + (double) partial;
	}

	public static double dayCount() {
		var level = level();
		return level == null ? 0 : level.getDayTime() / TICKS_PER_DAY;
	}

	public static double limbSwing() {
		return limbSwing;
	}

	public static double limbSpeed() {
		return limbSpeed;
	}

	public static double age() {
		return age;
	}

	public static double headPitch() {
		return headPitch;
	}

	public static double headYaw() {
		return headYaw;
	}

	public static double playerPosX() {
		return playerX;
	}

	public static double playerPosY() {
		return playerY;
	}

	public static double playerPosZ() {
		return playerZ;
	}

	public static double playerRotX() {
		var player = Minecraft.getInstance().player;
		return player == null ? 0 : radians(player.getViewXRot(partial));
	}

	public static double playerRotY() {
		var player = Minecraft.getInstance().player;
		return player == null ? 0 : radians(player.getViewYRot(partial) + 180);
	}

	public static double frameTime() {
		return seconds;
	}

	public static double frameCounter() {
		return frame;
	}

	public static double dimension() {
		var level = level();
		if (level == null) {
			return 0;
		}
		if (level.dimension() == Level.NETHER) {
			return -1;
		}
		return level.dimension() == Level.END ? 1 : 0;
	}

	public static double ruleIndex() {
		return rule;
	}

	public static double health() {
		var living = living();
		return living == null ? 0 : living.getHealth();
	}

	public static double maxHealth() {
		var living = living();
		return living == null ? 0 : living.getMaxHealth();
	}

	public static double hurtTime() {
		var living = living();
		return living == null || living.hurtTime <= 0 ? 0 : living.hurtTime - between;
	}

	public static double deathTime() {
		var living = living();
		return living == null || living.deathTime <= 0 ? 0 : living.deathTime + between;
	}

	public static double angerTime() {
		return entity instanceof NeutralMob mob ? Math.max(0, mob.getRemainingPersistentAngerTime() - between) : 0;
	}

	public static double angerTimeStart() {
		int left = entity instanceof NeutralMob mob ? mob.getRemainingPersistentAngerTime() : 0;
		if (memory == null) {
			return left;
		}
		memory.anger = left == 0 ? 0 : Math.max(memory.anger, left);
		return memory.anger;
	}

	public static double posX() {
		return entity == null ? 0 : Mth.lerp(between, entity.xo, entity.getX());
	}

	public static double posY() {
		return entity == null ? 0 : Mth.lerp(between, entity.yo, entity.getY());
	}

	public static double posZ() {
		return entity == null ? 0 : Mth.lerp(between, entity.zo, entity.getZ());
	}

	public static double rotX() {
		return entity == null ? 0 : radians(entity.getViewXRot(between));
	}

	/** Mobs turn their body slower than their head, and models are drawn like the body. */
	public static double rotY() {
		if (entity == null) {
			return 0;
		}
		var living = living();
		float degrees = living == null ? entity.getViewYRot(between) : Mth.rotLerp(between, living.yBodyRotO, living.yBodyRot);
		return radians(degrees + 180);
	}

	public static double swingProgress() {
		return swing;
	}

	public static double id() {
		return entity == null ? 0 : entity.getId();
	}

	public static boolean isAggressive() {
		return entity instanceof Mob mob && mob.isAggressive();
	}

	public static boolean isAlive() {
		return entity != null && entity.isAlive();
	}

	public static boolean isBurning() {
		return entity != null && entity.isOnFire();
	}

	public static boolean isChild() {
		var living = living();
		return living != null && living.isBaby();
	}

	public static boolean isGlowing() {
		return entity != null && entity.isCurrentlyGlowing();
	}

	public static boolean isHurt() {
		var living = living();
		return living != null && living.hurtTime > 0;
	}

	public static boolean isInHand() {
		return false;
	}

	public static boolean isInItemFrame() {
		return false;
	}

	public static boolean isInGround() {
		return false;
	}

	/** Minecraft draws entities on the screen without a shadow, and only there. */
	public static boolean isInGui() {
		return entity != null && !Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderShadow;
	}

	public static boolean isInLava() {
		return entity != null && entity.isInLava();
	}

	public static boolean isInWater() {
		return entity != null && entity.isInWater();
	}

	public static boolean isInvisible() {
		return entity != null && entity.isInvisible();
	}

	public static boolean isOnGround() {
		return entity != null && entity.onGround();
	}

	public static boolean isOnHead() {
		return false;
	}

	public static boolean isOnShoulder() {
		return onShoulder;
	}

	public static boolean isRidden() {
		return entity != null && entity.isVehicle();
	}

	public static boolean isRiding() {
		return entity != null && entity.isPassenger();
	}

	public static boolean isSitting() {
		return switch (entity) {
			case TamableAnimal pet -> pet.isInSittingPose();
			case Fox fox -> fox.isSitting();
			case Panda panda -> panda.isSitting();
			case Camel camel -> camel.isCamelSitting();
			case null, default -> false;
		};
	}

	public static boolean isSneaking() {
		return entity != null && entity.isCrouching();
	}

	public static boolean isSprinting() {
		return entity != null && entity.isSprinting();
	}

	public static boolean isTamed() {
		return entity instanceof TamableAnimal pet ? pet.isTame() : entity instanceof AbstractHorse horse && horse.isTamed();
	}

	public static boolean isWet() {
		return entity != null && entity.isInWaterRainOrBubble();
	}
}
