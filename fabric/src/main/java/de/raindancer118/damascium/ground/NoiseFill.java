package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.OreVeinifier;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * Puts stone and water into a new chunk, in place of {@code NoiseBasedChunkGenerator.doFill}. Most cells are all stone or all air, which
 * {@link DensityBounds} and {@link AirHeights} prove without a look at single blocks. Only the others are visited block by block. Theorems
 * 3 and 4 of docs/proof/ground.md.
 */
public final class NoiseFill {
	/** Only there to get the name of the method, which differs between the loaders. */
	private interface SetBlockState extends Serializable {
		BlockState set(LevelChunkSection section, int x, int y, int z, BlockState state, boolean lock);
	}

	/** What {@link OreVeinifier} has in private constants. */
	static final int VEINS_MIN_Y = -60;
	static final int VEINS_MAX_Y = 50;
	static final double VEIN_THRESHOLD = 0.4F;
	static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(NoiseBasedChunkGenerator.class, "damascium$fill")
			&& !ForeignMixins.isChanged(NoiseBasedChunkGenerator.class, "damascium$sameEverywhere")
			&& Stream.of(NoiseChunk.class, NoiseChunk.NoiseInterpolator.class, NoiseChunk.CacheAllInCell.class, NoiseChunk.CacheOnce.class,
					NoiseChunk.Cache2D.class, Aquifer.NoiseBasedAquifer.class, Aquifer.FluidStatus.class, OreVeinifier.class,
					Beardifier.class, DensityFunctions.Ap2.class, DensityFunctions.Clamp.class, DensityFunctions.Constant.class,
					DensityFunctions.HolderHolder.class, DensityFunctions.Mapped.class, DensityFunctions.MulOrAdd.class,
					DensityFunctions.RangeChoice.class).noneMatch(ForeignMixins::isIn);
	private static final boolean IS_WRITING_UNCHANGED = !ForeignMixins.isChanged(LevelChunkSection.class,
			ForeignMixins.name((SetBlockState) LevelChunkSection::setBlockState));
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final NoiseChunk noise;
	private final ChunkAccess chunk;
	private final Aquifer aquifer;
	private final BlockState stone;
	private final int firstCellY;
	private final int cellCountY;
	private final int cellWidth;
	private final int cellHeight;
	private final int minX;
	private final int minZ;
	/** Of every block in the selected cell, from the highest layer down. */
	private final double[] densities;
	private final DensityBounds densityBounds;
	/** Null if there are no ore veins. */
	private final DensityBounds toggleBounds;
	private final AirHeights airHeights;
	/** Whether the aquifer never asks for something that is interpolated within the cell. */
	private final boolean isAquiferIndependent;
	private final Heightmap oceanFloor;
	private final Heightmap worldSurface;
	/** Sections that were empty before, where whole rows can be written at once. Null if every block has to be set on its own. */
	private final boolean[] emptySections;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	/** @return whether everything is the way that the proof needs it */
	public static boolean isPossible(NoiseChunk noise, ChunkAccess chunk, NoiseGeneratorSettings settings) {
		return IS_UNCHANGED && noise.blender == Blender.empty()
				&& ((GroundRules) noise).damascium$functions().density() instanceof NoiseChunk.CacheAllInCell
				&& (noise.aquifer().getClass() == Aquifer.NoiseBasedAquifer.class
						|| !settings.isAquifersEnabled() && noise.aquifer().getClass().getNestHost() == Aquifer.class)
				&& !SharedConstants.debugVoidTerrain(chunk.getPos());
	}

	/**
	 * @param firstCellY the lowest cell, counted from height 0
	 * @param cellCountY how many cells are above each other
	 */
	public NoiseFill(NoiseChunk noise, ChunkAccess chunk, NoiseGeneratorSettings settings, Aquifer.FluidPicker fluids, int firstCellY,
			int cellCountY) {
		this.noise = noise;
		this.chunk = chunk;
		this.firstCellY = firstCellY;
		this.cellCountY = cellCountY;
		aquifer = noise.aquifer();
		stone = settings.defaultBlock();
		cellWidth = noise.cellWidth();
		cellHeight = noise.cellHeight();
		minX = chunk.getPos().getMinBlockX();
		minZ = chunk.getPos().getMinBlockZ();
		var rules = (GroundRules) noise;
		var density = (NoiseChunk.CacheAllInCell) rules.damascium$functions().density();
		densities = density.values;
		densityBounds = DensityBounds.of(density, noise);
		toggleBounds = rules.damascium$veinToggle() == null ? null : DensityBounds.of(rules.damascium$veinToggle(), noise);
		airHeights = new AirHeights(aquifer, fluids, minX, minZ, firstCellY * cellHeight, cellCountY * cellHeight);
		isAquiferIndependent = !(aquifer instanceof Aquifer.NoiseBasedAquifer noisy) || noisy.barrierNoise instanceof ColumnCache.Plain
				|| noisy.barrierNoise instanceof DensityFunctions.Noise || noisy.barrierNoise instanceof DensityFunctions.Constant;
		oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		emptySections = canWriteRows(stone) ? findEmptySections(chunk) : null;
	}

	/** @return whether the block changes nothing but the number of blocks in a section and both height maps */
	private static boolean canWriteRows(BlockState stone) {
		return IS_WRITING_UNCHANGED && !stone.isAir() && stone.getFluidState().isEmpty() && !stone.isRandomlyTicking()
				&& Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(stone) && Heightmap.Types.WORLD_SURFACE_WG.isOpaque().test(stone);
	}

	private static boolean[] findEmptySections(ChunkAccess chunk) {
		var empty = new boolean[chunk.getSectionsCount()];
		for (int i = 0; i < empty.length; i++) {
			empty[i] = chunk.getSection(i).hasOnlyAir();
		}
		return empty;
	}

	public void fill() {
		int cellCount = 16 / cellWidth;
		noise.initializeForFirstCellX();
		for (int x = 0; x < cellCount; x++) {
			noise.advanceCellX(x);
			for (int z = 0; z < cellCount; z++) {
				for (int y = cellCountY - 1; y >= 0; y--) {
					fillCell(x, y, z);
				}
			}
			if (x == cellCount - 1) {
				askAboutLastBlock();
			}
			noise.swapSlices();
		}
		noise.stopInterpolation();
	}

	private void fillCell(int cellX, int cellY, int cellZ) {
		int x = minX + cellX * cellWidth;
		int y = (firstCellY + cellY) * cellHeight;
		int z = minZ + cellZ * cellWidth;
		densityBounds.compute(cellY, cellZ);
		if (densityBounds.high <= 0 && isAllAir(y)) {
			return;
		}
		boolean mayHaveVeins = mayHaveVeins(cellY, cellZ, y);
		if (densityBounds.low > 0 && !mayHaveVeins && emptySections != null) {
			fillStone(x, y, z);
			return;
		}
		noise.selectCellYZ(cellY, cellZ);
		if (mayHaveVeins || !isAquiferIndependent) {
			fillInterpolated(x, y, z);
		} else {
			fillByDensity(x, y, z);
		}
	}

	/**
	 * The caves, which come later, read from the aquifer whether a fluid has to flow, without asking about their block first. What they get
	 * is the answer for the last block that was filled, so that block must be asked about as Minecraft does it.
	 */
	private void askAboutLastBlock() {
		if (densityBounds.low > 0) {
			aquifer.computeSubstance(noise, 1);
			return;
		}
		double last = (double) (cellWidth - 1) / cellWidth;
		noise.selectCellYZ(0, 16 / cellWidth - 1);
		noise.updateForY(firstCellY * cellHeight, 0);
		noise.updateForX(minX + 15, last);
		noise.updateForZ(minZ + 15, last);
		noise.getInterpolatedState();
	}

	private boolean isAllAir(int minY) {
		for (int y = minY + cellHeight - 1; y >= minY; y--) {
			if (!airHeights.isAirAt(y)) {
				return false;
			}
		}
		return true;
	}

	private boolean mayHaveVeins(int cellY, int cellZ, int minY) {
		if (toggleBounds == null || minY > VEINS_MAX_Y || minY + cellHeight <= VEINS_MIN_Y) {
			return false;
		}
		toggleBounds.compute(cellY, cellZ);
		return !(toggleBounds.high < VEIN_THRESHOLD && toggleBounds.low > -VEIN_THRESHOLD);
	}

	private void fillStone(int minX, int minY, int minZ) {
		int maxY = minY + cellHeight - 1;
		for (int y = maxY; y >= minY; y--) {
			int index = chunk.getSectionIndex(y);
			var section = chunk.getSection(index);
			if (emptySections[index]) {
				BlockRows.fillSquare(section, minX & 15, y & 15, minZ & 15, cellWidth, stone);
			} else {
				for (int i = 0; i < cellWidth * cellWidth; i++) {
					section.setBlockState(minX + i / cellWidth & 15, y & 15, minZ + i % cellWidth & 15, stone, false);
				}
			}
		}
		for (int i = 0; i < cellWidth * cellWidth; i++) {
			int x = minX + i / cellWidth & 15;
			int z = minZ + i % cellWidth & 15;
			oceanFloor.update(x, maxY, z, stone);
			worldSurface.update(x, maxY, z, stone);
		}
	}

	/** Only uses the density, which {@code selectCellYZ} has computed for all blocks, and interpolates nothing else. */
	private void fillByDensity(int minX, int minY, int minZ) {
		int i = 0;
		for (int inCellY = cellHeight - 1; inCellY >= 0; inCellY--) {
			int y = minY + inCellY;
			var section = chunk.getSection(chunk.getSectionIndex(y));
			noise.inCellY = inCellY;
			for (int x = 0; x < cellWidth; x++) {
				noise.inCellX = x;
				for (int z = 0; z < cellWidth; z++) {
					double density = densities[i++];
					if (density > 0) {
						setBlock(section, minX + x, y, minZ + z, stone);
					} else if (!airHeights.isAirAt(y)) {
						noise.inCellZ = z;
						noise.interpolationCounter++;
						putBlock(section, minX + x, y, minZ + z, aquifer.computeSubstance(noise, density));
					}
				}
			}
		}
	}

	/** Interpolates everything for every block as Minecraft does, except where there can only be air. */
	private void fillInterpolated(int minX, int minY, int minZ) {
		int i = 0;
		for (int inCellY = cellHeight - 1; inCellY >= 0; inCellY--) {
			int y = minY + inCellY;
			var section = chunk.getSection(chunk.getSectionIndex(y));
			noise.updateForY(y, (double) inCellY / cellHeight);
			for (int x = 0; x < cellWidth; x++) {
				noise.updateForX(minX + x, (double) x / cellWidth);
				for (int z = 0; z < cellWidth; z++) {
					if (densities[i++] > 0 || !airHeights.isAirAt(y)) {
						noise.updateForZ(minZ + z, (double) z / cellWidth);
						putBlock(section, minX + x, y, minZ + z, noise.getInterpolatedState());
					}
				}
			}
		}
	}

	/** @param state the answer of Minecraft's functions, where null stands for stone */
	private void putBlock(LevelChunkSection section, int x, int y, int z, BlockState state) {
		var block = state == null ? stone : state;
		if (block != AIR) {
			setBlock(section, x, y, z, block);
			if (aquifer.shouldScheduleFluidUpdate() && !block.getFluidState().isEmpty()) {
				chunk.markPosForPostprocessing(pos.set(x, y, z));
			}
		}
	}

	private void setBlock(LevelChunkSection section, int x, int y, int z, BlockState state) {
		section.setBlockState(x & 15, y & 15, z & 15, state, false);
		oceanFloor.update(x & 15, y, z & 15, state);
		worldSurface.update(x & 15, y, z & 15, state);
	}
}
