package de.raindancer118.damascium.effects;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** One part of a {@link Moving} block. Unlike a falling one it still has its neighbors, so the light on it stays as it was. */
public final class MovingPart extends MovingBlockRenderState {
	private final ClientLevel level;
	private final Moving moving;
	private final int part;

	MovingPart(ClientLevel level, Moving moving, int part) {
		this.level = level;
		this.moving = moving;
		this.part = part;
		randomSeedPos = moving.pos;
		blockPos = moving.pos;
		blockState = moving.state;
		cardinalLighting = level.cardinalLighting();
		lightEngine = level.getLightEngine();
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return level.getBlockState(pos);
	}

	/** On its way it also shows the side that will touch a wall, and in the wall it is dark. */
	@Override
	public int getBrightness(LightLayer layer, BlockPos pos) {
		return super.getBrightness(layer, pos.distManhattan(blockPos) == 1 && level.getBlockState(pos).isSolidRender() ? blockPos : pos);
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return level.getBlockEntity(pos);
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver color) {
		return level.getBlockTint(pos, color);
	}

	@Override
	public int getHeight() {
		return level.getHeight();
	}

	@Override
	public int getMinY() {
		return level.getMinY();
	}

	/** @return the model with only this part of it */
	public BlockStateModel of(BlockStateModel whole) {
		return moving.parts() == 1 ? whole : new PartialModel(whole, quad -> moving.has(part, quad));
	}
}
