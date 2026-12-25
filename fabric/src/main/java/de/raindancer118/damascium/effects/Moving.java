package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A block that moves although it stays in its place. Until it rests again it is no part of the terrain. */
abstract class Moving {
	/** What has happened with it so far. The terrain needs a moment for each step. */
	enum Step {
		/** Still in the terrain. */
		LEAVING,
		/** Only drawn here. */
		FREE,
		/** At rest, and drawn here until the terrain has it back. */
		RETURNING
	}

	final BlockPos pos;
	final BlockState state;
	Step step = Step.LEAVING;
	/** In ticks. When the step began. */
	float since;

	Moving(BlockPos pos, BlockState state) {
		this.pos = pos.immutable();
		this.state = state;
	}

	/** @return whether it stands exactly where the terrain will have it, for good */
	abstract boolean isAtRest(float now);

	/** @return how many parts move on their own */
	int parts() {
		return 1;
	}

	/** Turns one of the parts from its place at rest to where it is now. */
	abstract void place(int part, float now, PoseStack pose);

	/** @return the model with only this part of it */
	BakedModel part(int part, BakedModel whole) {
		return whole;
	}
}
