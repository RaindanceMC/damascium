package de.raindancer118.damascium.horizon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** An empty world that remembers which color of the biome a block wants. */
final class Questions implements BlockAndTintGetter {
	/** Null if nobody has asked. */
	ColorResolver asked;

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver resolver) {
		asked = resolver;
		return -1;
	}

	@Override
	public float getShade(Direction direction, boolean shaded) {
		return 1;
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return null;
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return Blocks.AIR.defaultBlockState();
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return Fluids.EMPTY.defaultFluidState();
	}

	@Override
	public int getHeight() {
		return 0;
	}

	@Override
	public int getMinBuildHeight() {
		return 0;
	}
}
