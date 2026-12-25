package de.raindancer118.damascium.effects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/**
 * The world around a {@link Moving} block. On its way it also shows the side that touches a wall at rest. Minecraft lights that one like
 * the inside of the wall, where it is dark.
 */
record OwnLight(BlockAndTintGetter level, BlockPos place) implements BlockAndTintGetter {
	@Override
	public int getBrightness(LightLayer layer, BlockPos pos) {
		boolean isWall = pos.distManhattan(place) == 1 && level.getBlockState(pos).isSolidRender(level, pos);
		return level.getBrightness(layer, isWall ? place : pos);
	}

	@Override
	public float getShade(Direction side, boolean shade) {
		return level.getShade(side, shade);
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return level.getLightEngine();
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver color) {
		return level.getBlockTint(pos, color);
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return level.getBlockEntity(pos);
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return level.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return level.getFluidState(pos);
	}

	@Override
	public int getHeight() {
		return level.getHeight();
	}

	@Override
	public int getMinBuildHeight() {
		return level.getMinBuildHeight();
	}
}
