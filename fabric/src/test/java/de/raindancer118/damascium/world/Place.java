package de.raindancer118.damascium.world;

import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Three by three chunks, one of them missing. */
record Place(ProtoChunk[] chunks) implements CollisionGetter {
	static Place random(Random random) {
		var chunks = new ProtoChunk[9];
		for (int i = 0; i < 8; i++) {
			chunks[i] = Chunks.random(random, i % 3 - 1, i / 3 - 1, random.nextDouble());
		}
		return new Place(chunks);
	}

	static Place full(BlockState state) {
		var chunks = new ProtoChunk[9];
		for (int i = 0; i < 9; i++) {
			chunks[i] = Chunks.full(state, i % 3 - 1, i / 3 - 1);
		}
		return new Place(chunks);
	}

	@Override
	public BlockGetter getChunkForCollisions(int x, int z) {
		return x < -1 || x > 1 || z < -1 || z > 1 ? null : chunks[(z + 1) * 3 + x + 1];
	}

	@Override
	public WorldBorder getWorldBorder() {
		return new WorldBorder();
	}

	@Override
	public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
		return List.of();
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public int getHeight() {
		return Chunks.HEIGHT.getHeight();
	}

	@Override
	public int getMinBuildHeight() {
		return Chunks.HEIGHT.getMinBuildHeight();
	}
}
