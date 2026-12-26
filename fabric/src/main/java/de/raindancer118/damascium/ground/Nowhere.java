package de.raindancer118.damascium.ground;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A world with nothing in it, where trees can grow. Minecraft only wants a {@link LevelSimulatedReader} for that, but NeoForge asks the
 * ground whether a tree may turn it into dirt, and takes for granted that the same object is a {@link LevelReader}.
 */
enum Nowhere implements LevelSimulatedReader, LevelReader {
	INSTANCE;

	private static UnsupportedOperationException missing() {
		return new UnsupportedOperationException("There is no real world around this tree");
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
	public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> wanted) {
		return wanted.test(getBlockState(pos));
	}

	@Override
	public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> wanted) {
		return wanted.test(getFluidState(pos));
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public <T extends BlockEntity> Optional<T> getBlockEntity(BlockPos pos, BlockEntityType<T> type) {
		return Optional.empty();
	}

	@Override
	public BlockPos getHeightmapPos(Heightmap.Types type, BlockPos pos) {
		return pos;
	}

	@Override
	public int getHeight(Heightmap.Types type, int x, int z) {
		return 0;
	}

	@Override
	public int getHeight() {
		return DimensionType.Y_SIZE;
	}

	@Override
	public int getMinBuildHeight() {
		return DimensionType.MIN_Y;
	}

	@Override
	public int getSeaLevel() {
		return 0;
	}

	@Override
	public int getSkyDarken() {
		return 0;
	}

	@Override
	public float getShade(Direction direction, boolean shaded) {
		return 1;
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver resolver) {
		return -1;
	}

	@Override
	public boolean isClientSide() {
		return false;
	}

	@Override
	public boolean hasChunk(int x, int z) {
		return false;
	}

	@Override
	public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean isRequired) {
		return null;
	}

	@Override
	public BlockGetter getChunkForCollisions(int x, int z) {
		return null;
	}

	@Override
	public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
		return List.of();
	}

	@Override
	public WorldBorder getWorldBorder() {
		return new WorldBorder();
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return FeatureFlags.DEFAULT_FLAGS;
	}

	@Override
	public LevelLightEngine getLightEngine() {
		throw missing();
	}

	@Override
	public BiomeManager getBiomeManager() {
		throw missing();
	}

	@Override
	public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
		throw missing();
	}

	@Override
	public DimensionType dimensionType() {
		throw missing();
	}

	@Override
	public RegistryAccess registryAccess() {
		throw missing();
	}
}
