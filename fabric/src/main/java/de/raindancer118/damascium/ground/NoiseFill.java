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
 * Puts stone and water into a new chunk, and only looks at the blocks of a cell if they are not all the same. docs/proof/ground.md,
 * theorems 3 and 4.
 */
public final class NoiseFill {
	private interface Setting extends Serializable {
		BlockState set(LevelChunkSection section, int x, int y, int z, BlockState state, boolean lock);
	}

	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** What {@link OreVeinifier} has in private constants. */
	static final int VEINS_FROM = -60;
	static final int VEINS_TO = 50;
	static final double VEINS = 0.4F;
	static final boolean MINECRAFTS = !ForeignMixins.isChanged(NoiseBasedChunkGenerator.class, "damascium$fill")
			&& !ForeignMixins.isChanged(NoiseBasedChunkGenerator.class, "damascium$sameEverywhere")
			&& Stream.of(NoiseChunk.class, NoiseChunk.NoiseInterpolator.class, NoiseChunk.CacheAllInCell.class, NoiseChunk.CacheOnce.class,
					NoiseChunk.Cache2D.class, Aquifer.NoiseBasedAquifer.class, Aquifer.FluidStatus.class, OreVeinifier.class,
					Beardifier.class, DensityFunctions.Ap2.class, DensityFunctions.Clamp.class, DensityFunctions.Constant.class,
					DensityFunctions.HolderHolder.class, DensityFunctions.Mapped.class, DensityFunctions.MulOrAdd.class,
					DensityFunctions.RangeChoice.class).noneMatch(ForeignMixins::isIn);
	private static final boolean WRITES = !ForeignMixins.isChanged(LevelChunkSection.class,
			ForeignMixins.name((Setting) LevelChunkSection::setBlockState));

	private final NoiseChunk noise;
	private final ChunkAccess chunk;
	private final Aquifer aquifer;
	private final BlockState stone;
	private final int bottom;
	private final int cells;
	private final int width;
	private final int height;
	private final int minX;
	private final int minZ;
	private final double[] densities;
	private final DensityBounds density;
	private final DensityBounds toggle;
	private final AirHeights air;
	/** Whether the aquifer can do without the interpolations. */
	private final boolean isAlone;
	private final Heightmap floor;
	private final Heightmap surface;
	/** Sections that had nothing in them, so that whole rows can be written at once. Null if every single block counts. */
	private final boolean[] isEmpty;
	private final BlockPos.MutableBlockPos place = new BlockPos.MutableBlockPos();

	/** @return whether everything is the way it has to be for the proof */
	public static boolean isPossible(NoiseChunk noise, ChunkAccess chunk, NoiseGeneratorSettings settings) {
		return MINECRAFTS && noise.blender == Blender.empty()
				&& ((GroundRules) noise).damascium$functions().density() instanceof NoiseChunk.CacheAllInCell
				&& (noise.aquifer().getClass() == Aquifer.NoiseBasedAquifer.class
						|| !settings.isAquifersEnabled() && noise.aquifer().getClass().getNestHost() == Aquifer.class)
				&& !SharedConstants.debugVoidTerrain(chunk.getPos());
	}

	/** @param bottom the lowest cell, counted from height 0 */
	public NoiseFill(NoiseChunk noise, ChunkAccess chunk, NoiseGeneratorSettings settings, Aquifer.FluidPicker fluids, int bottom,
			int cells) {
		this.noise = noise;
		this.chunk = chunk;
		this.bottom = bottom;
		this.cells = cells;
		aquifer = noise.aquifer();
		stone = settings.defaultBlock();
		width = noise.cellWidth();
		height = noise.cellHeight();
		minX = chunk.getPos().getMinBlockX();
		minZ = chunk.getPos().getMinBlockZ();
		var rules = (GroundRules) noise;
		densities = ((NoiseChunk.CacheAllInCell) rules.damascium$functions().density()).values;
		density = DensityBounds.of(rules.damascium$functions().density());
		toggle = rules.damascium$toggle() == null ? null : DensityBounds.of(rules.damascium$toggle());
		air = new AirHeights(aquifer, fluids, minX, minZ, bottom * height, cells * height);
		isAlone = !(aquifer instanceof Aquifer.NoiseBasedAquifer places) || places.barrierNoise instanceof ColumnCache.Plain
				|| places.barrierNoise instanceof DensityFunctions.Noise || places.barrierNoise instanceof DensityFunctions.Constant;
		floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		boolean isPlain = WRITES && !stone.isAir() && stone.getFluidState().isEmpty() && !stone.isRandomlyTicking()
				&& Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(stone) && Heightmap.Types.WORLD_SURFACE_WG.isOpaque().test(stone);
		isEmpty = isPlain ? new boolean[chunk.getSectionsCount()] : null;
		for (int i = 0; isPlain && i < isEmpty.length; i++) {
			isEmpty[i] = chunk.getSection(i).hasOnlyAir();
		}
	}

	public void fill() {
		noise.initializeForFirstCellX();
		for (int x = 0; x < 16 / width; x++) {
			noise.advanceCellX(x);
			for (int z = 0; z < 16 / width; z++) {
				for (int y = cells - 1; y >= 0; y--) {
					density.find(y, z);
					int low = (bottom + y) * height;
					if (density.high <= 0 && isAir(low)) {
						continue;
					}
					boolean hasVeins = hasVeins(y, z, low);
					if (density.low > 0 && !hasVeins && isEmpty != null) {
						fillStone(minX + x * width, low, minZ + z * width);
					} else {
						noise.selectCellYZ(y, z);
						if (hasVeins || !isAlone) {
							visitAll(minX + x * width, low, minZ + z * width);
						} else {
							visit(minX + x * width, low, minZ + z * width);
						}
					}
				}
			}
			if (x == 16 / width - 1) {
				end();
			}
			noise.swapSlices();
		}
		noise.stopInterpolation();
	}

	/** Caves ask if lava has to flow without calculating it. What they get is the answer for the last block of the stone. */
	private void end() {
		if (density.low > 0) {
			aquifer.computeSubstance(noise, 1);
			return;
		}
		int last = width - 1;
		noise.selectCellYZ(0, 16 / width - 1);
		noise.updateForY(bottom * height, 0);
		noise.updateForX(minX + 15, (double) last / width);
		noise.updateForZ(minZ + 15, (double) last / width);
		noise.getInterpolatedState();
	}

	private boolean isAir(int low) {
		for (int y = low + height - 1; y >= low; y--) {
			if (!air.isAt(y)) {
				return false;
			}
		}
		return true;
	}

	private boolean hasVeins(int y, int z, int low) {
		if (toggle == null || low > VEINS_TO || low + height <= VEINS_FROM) {
			return false;
		}
		toggle.find(y, z);
		return !(toggle.high < VEINS && toggle.low > -VEINS);
	}

	private void fillStone(int x, int low, int z) {
		for (int y = low + height - 1; y >= low; y--) {
			int index = chunk.getSectionIndex(y);
			var section = chunk.getSection(index);
			if (isEmpty[index]) {
				BlockRows.set(section, x & 15, y & 15, z & 15, width, stone);
			} else {
				for (int i = 0; i < width * width; i++) {
					section.setBlockState(x + i / width & 15, y & 15, z + i % width & 15, stone, false);
				}
			}
		}
		for (int i = 0; i < width * width; i++) {
			floor.update(x + i / width & 15, low + height - 1, z + i % width & 15, stone);
			surface.update(x + i / width & 15, low + height - 1, z + i % width & 15, stone);
		}
	}

	/** The density of each block is known, nothing else has to be interpolated. */
	private void visit(int minX, int low, int minZ) {
		int i = 0;
		for (int y = height - 1; y >= 0; y--) {
			var section = chunk.getSection(chunk.getSectionIndex(low + y));
			noise.inCellY = y;
			for (int x = 0; x < width; x++) {
				noise.inCellX = x;
				for (int z = 0; z < width; z++) {
					double density = densities[i++];
					if (density > 0) {
						write(section, minX + x, low + y, minZ + z, stone);
					} else if (!air.isAt(low + y)) {
						noise.inCellZ = z;
						noise.interpolationCounter++;
						decide(section, minX + x, low + y, minZ + z, aquifer.computeSubstance(noise, density));
					}
				}
			}
		}
	}

	/** Minecraft's way. */
	private void visitAll(int minX, int low, int minZ) {
		int i = 0;
		for (int y = height - 1; y >= 0; y--) {
			var section = chunk.getSection(chunk.getSectionIndex(low + y));
			noise.updateForY(low + y, (double) y / height);
			for (int x = 0; x < width; x++) {
				noise.updateForX(minX + x, (double) x / width);
				for (int z = 0; z < width; z++) {
					if (densities[i++] > 0 || !air.isAt(low + y)) {
						noise.updateForZ(minZ + z, (double) z / width);
						decide(section, minX + x, low + y, minZ + z, noise.getInterpolatedState());
					}
				}
			}
		}
	}

	private void decide(LevelChunkSection section, int x, int y, int z, BlockState state) {
		var block = state == null ? stone : state;
		if (block != AIR) {
			write(section, x, y, z, block);
			if (aquifer.shouldScheduleFluidUpdate() && !block.getFluidState().isEmpty()) {
				chunk.markPosForPostprocessing(place.set(x, y, z));
			}
		}
	}

	private void write(LevelChunkSection section, int x, int y, int z, BlockState state) {
		section.setBlockState(x & 15, y & 15, z & 15, state, false);
		floor.update(x & 15, y, z & 15, state);
		surface.update(x & 15, y, z & 15, state);
	}
}
