package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.View;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/** A copy of one section and its neighbours that a worker can read while the world changes. */
final class Region extends View {
	/** Blocks around the section that lighting and fluids look at. */
	static final int BORDER = 2;
	static final int SIZE = 16 + 2 * BORDER;
	/** What {@link #cell} tells: light as Minecraft packs it, and whether the block lets light pass its corners. */
	static final int LIGHT = 0xFF00FF;
	static final int LETS_LIGHT_BY = 1 << 28;
	/** What glowing blocks get, whatever light there is. */
	private static final int FULL_LIGHT = 0xF000F0;
	private static final int KNOWN = 1 << 30;
	private static final BlockState NOTHING = Blocks.AIR.defaultBlockState();

	/** Copies made in one frame. Neighbouring sections share most of them. */
	static final class Copies {
		private final Long2ObjectOpenHashMap<PalettedContainer<BlockState>> blocks = new Long2ObjectOpenHashMap<>();
		private final Long2ObjectOpenHashMap<Map<BlockPos, BlockEntity>> blockEntities = new Long2ObjectOpenHashMap<>();
	}

	/** What a worker reuses from section to section. */
	static final class Cache {
		private final Traits[] traits = new Traits[SIZE * SIZE * SIZE];
		private final Palettes palettes = new Palettes();
		private final byte[][] light = new byte[2][SIZE * SIZE * SIZE];
		private final int[] cells = new int[SIZE * SIZE * SIZE];
		private final float[] shades = new float[SIZE * SIZE * SIZE];
		private final Tint tint = new Tint();
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	}

	final Style style;
	private final ClientLevel level;
	private final int minX;
	private final int minY;
	private final int minZ;
	@SuppressWarnings("unchecked")
	private final PalettedContainer<BlockState>[] sections = new PalettedContainer[27];
	@SuppressWarnings("unchecked")
	private final Map<BlockPos, BlockEntity>[] blockEntities = new Map[9];
	private final DataLayer[][] lightData = new DataLayer[2][27];
	private final boolean[] filled;
	private Traits[] traits;
	private byte[][] light;
	private int[] cells;
	private float[] shades;
	private Tint tint;
	private BlockPos.MutableBlockPos cellPos;

	/**
	 * @param chunks the chunk itself and its eight neighbours, by row. Missing diagonal ones count as air, as with Minecraft
	 * @param filled in which of them leaves have no holes
	 */
	Region(ClientLevel level, Style style, int x, int y, int z, LevelChunk[] chunks, boolean[] filled, Copies copies) {
		super(level, x, y, z, chunks);
		this.level = level;
		this.style = style;
		this.filled = filled;
		minX = (x << 4) - BORDER;
		minY = (y << 4) - BORDER;
		minZ = (z << 4) - BORDER;
		for (int column = 0; column < 9; column++) {
			var chunk = chunks[column];
			if (chunk == null) {
				blockEntities[column] = Map.of();
				continue;
			}
			long position = chunk.getPos().toLong();
			var entities = copies.blockEntities.get(position);
			if (entities == null) {
				entities = chunk.getBlockEntities().isEmpty() ? Map.of() : Map.copyOf(chunk.getBlockEntities());
				copies.blockEntities.put(position, entities);
			}
			blockEntities[column] = entities;
			for (int offset = -1; offset <= 1; offset++) {
				int index = chunk.getSectionIndexFromSectionY(y + offset);
				if (index < 0 || index >= chunk.getSectionsCount()) {
					continue;
				}
				var section = chunk.getSection(index);
				if (section.hasOnlyAir()) {
					continue;
				}
				long key = SectionPos.asLong(chunk.getPos().x, y + offset, chunk.getPos().z);
				var copy = copies.blocks.get(key);
				if (copy == null) {
					copy = section.getStates().copy();
					copies.blocks.put(key, copy);
				}
				sections[column * 3 + offset + 1] = copy;
			}
		}
	}

	/** Unpacks the blocks. Runs on the worker. */
	void open(Cache cache) {
		traits = cache.traits;
		light = cache.light;
		cells = cache.cells;
		shades = cache.shades;
		tint = cache.tint;
		cellPos = cache.pos;
		tint.open(level, minX + BORDER, minY + BORDER, minZ + BORDER, Minecraft.getInstance().options.biomeBlendRadius().get());
		Arrays.fill(cells, 0);
		Arrays.fill(light[0], (byte) -1);
		Arrays.fill(light[1], (byte) -1);
		// Like Minecraft's own builders: what the engine publishes is never changed again, only replaced
		var engine = level.getLightEngine();
		for (int index = 0; index < 27; index++) {
			var position = SectionPos.of((minX + BORDER >> 4) + index / 3 % 3 - 1, (minY + BORDER >> 4) + index % 3 - 1, (minZ + BORDER >> 4) + index / 9 - 1);
			lightData[0][index] = engine.getLayerListener(LightLayer.SKY).getDataLayerData(position);
			lightData[1][index] = engine.getLayerListener(LightLayer.BLOCK).getDataLayerData(position);
		}
		for (int column = 0; column < 9; column++) {
			for (int offset = 0; offset < 3; offset++) {
				unpack(cache.palettes, sections[column * 3 + offset], (column % 3 - 1) * 16 + BORDER, (offset - 1) * 16 + BORDER, (column / 3 - 1) * 16 + BORDER, filled[column]);
			}
		}
	}

	/** Reads the part of a section that lies in here. @param startX and the others where it begins */
	private void unpack(Palettes from, PalettedContainer<BlockState> section, int startX, int startY, int startZ, boolean filled) {
		int endX = Math.min(SIZE, startX + 16);
		int endY = Math.min(SIZE, startY + 16);
		int endZ = Math.min(SIZE, startZ + 16);
		int firstX = Math.max(0, startX);
		Traits only = Traits.of(NOTHING);
		if (section != null) {
			from.open(section);
			only = from.only();
		}
		boolean whole = only == null && startX == BORDER && startY == BORDER && startZ == BORDER;
		if (whole) {
			from.unpack();
		}
		for (int y = Math.max(0, startY); y < endY; y++) {
			for (int z = Math.max(0, startZ); z < endZ; z++) {
				int row = (y * SIZE + z) * SIZE;
				if (only != null) {
					Arrays.fill(traits, row + firstX, row + endX, filled ? only.filled : only);
					continue;
				}
				int there = (y - startY << 4 | z - startZ) << 4;
				for (int x = firstX; x < endX; x++) {
					var block = whole ? from.unpacked(there | x - startX) : from.get(there | x - startX);
					traits[row + x] = filled ? block.filled : block;
				}
			}
		}
	}

	int index(BlockPos pos) {
		int x = pos.getX() - minX;
		int y = pos.getY() - minY;
		int z = pos.getZ() - minZ;
		return (x | y | z) < 0 || x >= SIZE || y >= SIZE || z >= SIZE ? -1 : (y * SIZE + z) * SIZE + x;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		int index = index(pos);
		if (index >= 0) {
			return traits[index].state;
		}
		// Models of mods may look further than any vanilla one
		int x = pos.getX() - minX - BORDER;
		int y = pos.getY() - minY - BORDER;
		int z = pos.getZ() - minZ - BORDER;
		if (Math.min(x, Math.min(y, z)) < -16 || Math.max(x, Math.max(y, z)) >= 32) {
			return NOTHING;
		}
		var section = sections[(((z >> 4) + 1) * 3 + (x >> 4) + 1) * 3 + (y >> 4) + 1];
		return section == null ? NOTHING : section.get(x & 15, y & 15, z & 15);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		int x = (pos.getX() - minX - BORDER >> 4) + 1;
		int z = (pos.getZ() - minZ - BORDER >> 4) + 1;
		return x < 0 || x > 2 || z < 0 || z > 2 ? null : blockEntities[z * 3 + x].get(pos);
	}

	@Override
	public int getBrightness(LightLayer layer, BlockPos pos) {
		int index = index(pos);
		if (index < 0) {
			return level.getBrightness(layer, pos);
		}
		return brightness(layer == LightLayer.SKY ? 0 : 1, index);
	}

	private int brightness(int kind, int index) {
		byte[] known = light[kind];
		if (known[index] < 0) {
			int x = index % SIZE - BORDER;
			int y = index / (SIZE * SIZE) - BORDER;
			int z = index / SIZE % SIZE - BORDER;
			var data = lightData[kind][(((z >> 4) + 1) * 3 + (x >> 4) + 1) * 3 + (y >> 4) + 1];
			// Without data the light comes from further above, that is for the engine to find
			known[index] = (byte) (data != null ? data.get(x & 15, y & 15, z & 15)
				: level.getBrightness(kind == 0 ? LightLayer.SKY : LightLayer.BLOCK, new BlockPos(minX + BORDER + x, minY + BORDER + y, minZ + BORDER + z)));
		}
		return known[index];
	}

	Traits traits(int index) {
		return traits[index];
	}

	/** Light of a block, worked out on first use. */
	int cell(int index) {
		int cell = cells[index];
		return cell != 0 ? cell : look(index);
	}

	/** How bright the block leaves the corners it touches. */
	float shade(int index) {
		cell(index);
		return shades[index];
	}

	private int look(int index) {
		var block = traits[index];
		int cell = KNOWN;
		if (block.fixed) {
			cell |= block.emissive ? FULL_LIGHT : brightness(0, index) << 20 | Math.max(brightness(1, index), block.emission) << 4;
			cell |= block.letsLightBy ? LETS_LIGHT_BY : 0;
			shades[index] = block.shade;
		} else {
			var state = block.state;
			var pos = cellPos.set(minX + index % SIZE, minY + index / (SIZE * SIZE), minZ + index / SIZE % SIZE);
			cell |= LevelRenderer.getLightColor(this, state, pos) & LIGHT;
			shades[index] = block.air ? 1 : state.getShadeBrightness(this, pos);
			if (block.air || !state.isViewBlocking(this, pos) || state.getLightBlock(this, pos) == 0) {
				cell |= LETS_LIGHT_BY;
			}
		}
		cells[index] = cell;
		return cell;
	}

	/** @return true if six solid neighbours hide the block completely */
	boolean isBuried(int index) {
		return traits[index - SIZE * SIZE].solid && traits[index + SIZE * SIZE].solid && traits[index - 1].solid && traits[index + 1].solid && traits[index - SIZE].solid && traits[index + SIZE].solid;
	}

	/** @return true if no side of the liquid in this block shows */
	boolean isSubmerged(int index) {
		return Liquids.hidden(traits[index].liquid, traits[index - SIZE * SIZE].liquid, traits[index + SIZE * SIZE].liquid, traits[index - SIZE].liquid, traits[index + SIZE].liquid, traits[index - 1].liquid,
			traits[index + 1].liquid);
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return level.getLightEngine();
	}

	@Override
	public float getShade(Direction direction, boolean shaded) {
		return level.getShade(direction, shaded && !style.shadesItself());
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver resolver) {
		return tint.at(pos, resolver);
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
