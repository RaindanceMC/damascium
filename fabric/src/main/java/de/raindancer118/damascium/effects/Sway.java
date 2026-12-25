package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.Settings;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Lanterns and signs that hang swing in the wind, and when somebody bumps into them. */
public final class Sway implements Source {
	/** When it was touched, how strongly, and in which direction. */
	private record Touch(float time, float force, float x, float z) {}

	/** In blocks. Farther away nobody sees it. */
	private static final int NEAR = 20;
	private static final int LEAVES = 25;
	private static final int MOST_LANTERNS = 48;
	/** Of the light of the sky. */
	private static final int OUTSIDE = 8;
	/** In ticks. */
	private static final float SWING = 26;
	private static final float CALMING = 34;
	private static final float EASING = 25;
	/** In degrees. */
	private static final float BY_WIND = 5;
	private static final float BY_TOUCH = 26;

	private static final Long2ObjectOpenHashMap<Touch> TOUCHES = new Long2ObjectOpenHashMap<>();
	private static boolean isOn;

	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int next;

	/** Swings around the point it hangs on. */
	static final class Lantern extends Moving {
		private final float phase;
		private final float open;
		/** When it has to come to rest, or as long as nobody knows. */
		private float end = Float.MAX_VALUE;

		Lantern(BlockPos pos, BlockState state, float open) {
			super(pos, state);
			phase = phase(pos);
			this.open = open;
		}

		private float ease(float now) {
			return Math.clamp(Math.min(now - since, end - now) / EASING, 0, 1);
		}

		@Override
		boolean isAtRest(float now) {
			return now >= end || now < since;
		}

		@Override
		void place(int part, float now, PoseStack pose) {
			float x = Wind.x();
			float z = Wind.z();
			float wind = byWind(now, phase, open * Wind.at(pos.getX(), pos.getZ())) * ease(now);
			float across = LeafFall.wave(now / (SWING * 1.31F) + phase) * wind * 0.3F;
			var touch = TOUCHES.get(pos.asLong());
			float touched = byTouch(now, touch);
			float leanX = wind * x - across * z + (touch == null ? 0 : touched * touch.x);
			float leanZ = wind * z + across * x + (touch == null ? 0 : touched * touch.z);
			pose.translate(0.5, 1, 0.5);
			pose.mulPose(Axis.ZP.rotationDegrees(leanX));
			pose.mulPose(Axis.XP.rotationDegrees(-leanZ));
			pose.translate(-0.5, -1, -0.5);
		}
	}

	private static float phase(BlockPos pos) {
		return (pos.getX() * 7 + pos.getZ() * 13 + pos.getY() * 3 & 31) / 31F;
	}

	/** Leans away from the wind and swings around that. */
	private static float byWind(float now, float phase, float wind) {
		return BY_WIND * wind * (0.45F + LeafFall.wave(now / SWING + phase));
	}

	private static float byTouch(float now, Touch touch) {
		if (touch == null) {
			return 0;
		}
		float time = now - touch.time;
		return time < 0 ? 0 : BY_TOUCH * touch.force * (float) Math.exp(-time / CALMING) * LeafFall.wave(time / SWING);
	}

	@Override
	public boolean isOn(Settings settings) {
		return settings.swayingLanterns;
	}

	@Override
	public int sites() {
		return Site.HANGING.bit;
	}

	@Override
	public void tick(Here here) {
		isOn = true;
		float now = Movers.now(0);
		TOUCHES.long2ObjectEntrySet().removeIf(touch -> Math.abs(now - touch.getValue().time) > 5 * CALMING);
		for (var moving : Movers.all()) {
			// Those far away may be none of the known places any more
			if (here.distance(moving.pos.getX() + 0.5, moving.pos.getY() + 0.5, moving.pos.getZ() + 0.5) > LEAVES * LEAVES) {
				release(moving, now);
			}
		}
		// Four of them in each tick
		int count = here.count(Site.HANGING);
		for (int i = 0; i < Math.min(4, count); i++) {
			next = (next + 1) % count;
			look(here, pos.set(here.place(Site.HANGING, next)), now);
		}
	}

	private static void look(Here here, BlockPos.MutableBlockPos pos, float now) {
		var state = here.level.getBlockState(pos);
		double distance = here.distance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		if (!Site.HANGING.mayBe(state) || distance > LEAVES * LEAVES) {
			release(Movers.at(pos), now);
			return;
		}
		if (distance < NEAR * NEAR) {
			for (var entity : here.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.1))) {
				bump(pos, entity, now);
			}
		}
		if (!(state.getBlock() instanceof LanternBlock)) {
			return;
		}
		float open = here.level.getBrightness(LightLayer.SKY, pos) >= OUTSIDE ? 1 : 0;
		boolean isTouched = TOUCHES.containsKey(pos.asLong());
		if (open == 0 && !isTouched) {
			release(Movers.at(pos), now);
		} else if (Movers.at(pos) == null && distance < NEAR * NEAR && Movers.all().size() < MOST_LANTERNS) {
			Movers.add(new Lantern(pos, state, open));
		}
	}

	/** @param moving anything, or null */
	private static void release(Moving moving, float now) {
		if (moving instanceof Lantern lantern && lantern.end == Float.MAX_VALUE) {
			lantern.end = now + EASING;
		}
	}

	private static void bump(BlockPos pos, Entity entity, float now) {
		float x = (float) (entity.getX() - entity.xo);
		float z = (float) (entity.getZ() - entity.zo);
		float speed = Mth.sqrt(x * x + z * z);
		if (speed > 0.03F) {
			touch(pos, x / speed, z / speed, Math.min(1, speed * 4), now);
		}
	}

	private static void touch(BlockPos pos, float x, float z, float force, float now) {
		var before = TOUCHES.get(pos.asLong());
		// Whoever stands in it does not start it anew all the time
		if (before == null || now - before.time > SWING * 0.7F) {
			TOUCHES.put(pos.asLong(), new Touch(now, force, x, z));
		}
	}

	/** Somebody hits a block. */
	public static void hit(BlockPos pos, double fromX, double fromZ) {
		if (!isOn || !Effects.isRunning() || !Site.HANGING.mayBe(Effects.HERE.level.getBlockState(pos))) {
			return;
		}
		float x = (float) (pos.getX() + 0.5 - fromX);
		float z = (float) (pos.getZ() + 0.5 - fromZ);
		float length = Math.max(0.1F, Mth.sqrt(x * x + z * z));
		touch(pos, x / length, z / length, 0.8F, Movers.now(0));
		look(Effects.HERE, new BlockPos.MutableBlockPos().set(pos), Movers.now(0));
	}

	/** Whether a sign swings, so that it looks different in every frame. */
	public static boolean moves(BlockEntity sign) {
		return isOn && Effects.isRunning() && sign instanceof HangingSignBlockEntity && sign.getLevel() == Effects.HERE.level
				&& (TOUCHES.containsKey(sign.getBlockPos().asLong()) || isInWind(sign.getBlockPos()));
	}

	private static boolean isInWind(BlockPos pos) {
		return Effects.HERE.distance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < NEAR * NEAR
				&& Effects.HERE.level.getBrightness(LightLayer.SKY, pos) >= OUTSIDE;
	}

	/** @return how far the board swings to its front, in degrees */
	public static float angle(BlockEntity sign, float partialTick) {
		if (!moves(sign)) {
			return 0;
		}
		var pos = sign.getBlockPos();
		float now = Movers.now(partialTick);
		double distance = Math.sqrt(Effects.HERE.distance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
		// Comes to rest towards the border, where it is drawn like all the others again
		float near = (float) Math.clamp((NEAR - distance) / 4, 0, 1);
		float wind = isInWind(pos) ? byWind(now, phase(pos), Wind.at(pos.getX(), pos.getZ()) * near) * 0.6F : 0;
		return Math.clamp(wind + byTouch(now, TOUCHES.get(pos.asLong())) * 0.7F, -25, 25);
	}

	static void stop() {
		isOn = false;
		TOUCHES.clear();
		Movers.all().forEach(moving -> release(moving, Movers.now(0)));
	}
}
