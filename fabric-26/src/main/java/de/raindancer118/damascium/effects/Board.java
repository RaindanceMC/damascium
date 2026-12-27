package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.RotationSegment;

/** A hanging sign that swings. Since its board is a part of the terrain, that has to leave it out meanwhile. */
public final class Board extends Moving {
	/** Until it hangs the way it is meant to, in ticks. */
	private static final float EASING = 10;

	private final SignBlockEntity sign;
	private final float yaw;

	private Board(SignBlockEntity sign) {
		super(sign.getBlockPos(), sign.getBlockState());
		this.sign = sign;
		yaw = state.getBlock() instanceof WallHangingSignBlock ? state.getValue(WallHangingSignBlock.FACING).toYRot()
				: RotationSegment.convertToDegrees(state.getValue(CeilingHangingSignBlock.ROTATION));
	}

	/**
	 * To be called in every frame that shows it.
	 *
	 * @return the board if it is not in its place, so that the text goes with it, or null
	 */
	public static Board of(SignBlockEntity sign) {
		var moving = Movers.at(sign.getBlockPos());
		if (moving == null || moving.state != sign.getBlockState()) {
			if (Sway.moves(sign)) {
				Movers.add(new Board(sign));
			}
			return null;
		}
		return moving instanceof Board board && board.step == Step.FREE ? board : null;
	}

	@Override
	boolean isAtRest(float now) {
		return !Sway.moves(sign) || now < since;
	}

	@Override
	void place(int part, float now, PoseStack pose) {
		swing(pose, now - Movers.now(0));
	}

	/** Around the points it hangs on. */
	public void swing(PoseStack pose, float partialTick) {
		float angle = Sway.angle(sign, partialTick) * Math.clamp((Movers.now(partialTick) - since) / EASING, 0, 1);
		pose.translate(0.5, 1, 0.5);
		pose.rotateDegrees(Axis.YP, -yaw);
		pose.rotateDegrees(Axis.XP, angle);
		pose.rotateDegrees(Axis.YP, yaw);
		pose.translate(-0.5, -1, -0.5);
	}
}
