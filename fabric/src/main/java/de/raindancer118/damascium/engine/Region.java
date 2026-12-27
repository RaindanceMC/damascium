package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.platform.View;
import de.raindancer118.damascium.sharing.SharedLight;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/** A copy of one section and its neighbours that a worker can read while the world changes. */
final class Region extends View {
	/** Blocks around the section that lighting and fluids look at. */
	static final int BORDER = 2;
	static final int SIZE = 16 + 2 * BORDER;
	/**
	 * What {@link #cell} tells: light as Minecraft packs it, whether the block lets light pass its corners, and in the upper half
	 * {@link #shade}.
	 */
	static final int LIGHT = 0xFF00FF;
	static final int LETS_LIGHT_BY = 1 << 28;
	/** What glowing blocks get, whatever light there is. */
	static final int FULL_LIGHT = 0xF000F0;
	static final int KNOWN = 1 << 30;
	/** What {@link #rows} tells about the 20 blocks of a row, each of them in 21 bits of its own. */
	static final int AIR = 0;
	static final int SOLID = 21;
	/** Those of {@link BlockTraits#plain}. */
	static final int PLAIN = 42;
	/** The most kinds of blocks in one section that get numbers all at once. */
	private static final int MOST_KINDS = 256;
	/** The blocks of a row that belong to the section itself. */
	private static final long ROW = 0xFFFF << BORDER;
	private static final long KNOWN_ROW = 1L << 63;
	private static final BlockState NOTHING = Blocks.AIR.defaultBlockState();
	/** For each block in here: which of the 27 sections it lies in, and where. */
	private static final byte[] SECTION = new byte[SIZE * SIZE * SIZE];
	private static final char[] PLACE = new char[SIZE * SIZE * SIZE];
	/** Some mods let things glow that are no blocks, like the torch in a hand. Only Minecraft's own method tells about them then. */
	private static final boolean LIT_BY_OTHERS = isLitByOthers(LevelRenderer.class);
	/** Without data the light comes from further above, that is for the engine to find. */
	private static final byte[] MISSING = {};

	static {
		for (int index = 0; index < SECTION.length; index++) {
			int x = index % SIZE - BORDER;
			int y = index / (SIZE * SIZE) - BORDER;
			int z = index / SIZE % SIZE - BORDER;
			SECTION[index] = (byte) (((z >> 4) + 1) * 9 + ((x >> 4) + 1) * 3 + (y >> 4) + 1);
			PLACE[index] = (char) ((y & 15) << 8 | (z & 15) << 4 | x & 15);
		}
	}

	/** What a worker reuses from section to section. */
	static final class Cache {
		/** Which of the kinds each block is. Not the kind itself, storing thousands of references keeps the garbage collector busy. */
		private final char[] blocks = new char[SIZE * SIZE * SIZE];
		private BlockTraits[] kinds = new BlockTraits[1024];
		private long[] lanes = new long[1024];
		private final long[] rows = new long[SIZE * SIZE];
		/** The same for liquids, each row worked out on first use. */
		private final long[] wet = new long[SIZE * SIZE];
		private final byte[][] light = new byte[2 * 27][];
		private final long[] cells = new long[SIZE * SIZE * SIZE];
		private final float[] shades = new float[2 * 6];
		private final SectionBiomes biomes = new SectionBiomes();
		private final BiomeTint tint = new BiomeTint();
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	}

	final MeshStyle style;
	private final ClientLevel level;
	/** Leaves have no holes. */
	static final byte FILLED = 1;
	/** Grass is left out. */
	static final byte BARE = 2;

	private final int minX;
	private final int minY;
	private final int minZ;
	private final PackedBlocks[] sections = new PackedBlocks[27];
	@SuppressWarnings("unchecked")
	private final Map<BlockPos, BlockEntity>[] blockEntities = new Map[9];
	private final byte[] far;
	private boolean hasGrass;
	private Cache cache;
	private char[] blocks;
	private BlockTraits[] kinds;
	private int known;
	private long[] cells;
	private boolean anyWet;

	/**
	 * @param chunks the chunk itself and its eight neighbours, by row. Missing diagonal ones count as air, as with Minecraft
	 * @param far what is simpler in each of them, {@link #FILLED} and {@link #BARE}
	 */
	Region(ClientLevel level, MeshStyle style, int x, int y, int z, LevelChunk[] chunks, byte[] far, SectionCopies copies) {
		super(level, x, y, z, chunks, copies.told(chunks));
		this.level = level;
		this.style = style;
		this.far = far;
		minX = (x << 4) - BORDER;
		minY = (y << 4) - BORDER;
		minZ = (z << 4) - BORDER;
		for (int column = 0; column < 9; column++) {
			var chunk = chunks[column];
			if (chunk == null) {
				blockEntities[column] = Map.of();
				continue;
			}
			blockEntities[column] = copies.blockEntities(chunk);
			for (int offset = -1; offset <= 1; offset++) {
				int index = chunk.getSectionIndexFromSectionY(y + offset);
				if (index < 0 || index >= chunk.getSectionsCount()) {
					continue;
				}
				var section = chunk.getSection(index);
				if (section.hasOnlyAir()) {
					continue;
				}
				sections[column * 3 + offset + 1] = copies.of(SectionPos.asLong(chunk.getPos().x, y + offset, chunk.getPos().z),
						section.getStates());
			}
		}
	}

	/** Unpacks the blocks. Runs on the worker. */
	void open(Cache cache) {
		this.cache = cache;
		blocks = cache.blocks;
		kinds = cache.kinds;
		cells = cache.cells;
		known = 0;
		hasGrass = false;
		int blend = Minecraft.getInstance().options.biomeBlendRadius().get();
		cache.biomes.open(level, minX + BORDER, minY + BORDER, minZ + BORDER, blend);
		cache.tint.open(level, cache.biomes, minX + BORDER, minY + BORDER, minZ + BORDER, blend);
		Arrays.fill(cells, 0);
		Arrays.fill(cache.light, null);
		Arrays.fill(cache.rows, 0);
		for (int side = 0; side < 6; side++) {
			cache.shades[2 * side] = getShade(PackedQuad.DIRECTIONS[side], false);
			cache.shades[2 * side + 1] = getShade(PackedQuad.DIRECTIONS[side], true);
		}
		for (int column = 0; column < 9; column++) {
			for (int offset = 0; offset < 3; offset++) {
				unpack(sections[column * 3 + offset], (column % 3 - 1) * 16 + BORDER, (offset - 1) * 16 + BORDER,
						(column / 3 - 1) * 16 + BORDER, far[column]);
			}
		}
	}

	/**
	 * Reads the part of a section that lies in here.
	 * @param startX and the others where it begins
	 */
	private void unpack(PackedBlocks section, int startX, int startY, int startZ, byte far) {
		int firstX = Math.max(0, startX);
		int count = Math.min(SIZE, startX + 16) - firstX;
		int endY = Math.min(SIZE, startY + 16);
		int endZ = Math.min(SIZE, startZ + 16);
		int base = known;
		int only = -1;
		long row = 0;
		boolean few = false;
		if (section == null || section.only != null) {
			only = add(section == null ? NOTHING : section.only, far);
			row = cache.lanes[only] * ((1L << count) - 1);
		} else if (section.kinds() <= MOST_KINDS) {
			few = true;
			for (int number = 0; number < section.kinds(); number++) {
				add(section.state(number), far);
			}
		}
		for (int y = Math.max(0, startY); y < endY; y++) {
			for (int z = Math.max(0, startZ); z < endZ; z++) {
				int first = (y * SIZE + z) * SIZE + firstX;
				if (only >= 0) {
					Arrays.fill(blocks, first, first + count, (char) only);
				} else {
					int there = (y - startY << 4 | z - startZ) << 4 | firstX - startX;
					row = few ? section.read(there, count, base, cache.lanes, blocks, first)
							: readMany(section, there, count, first, far);
				}
				cache.rows[y * SIZE + z] |= row << firstX;
			}
		}
	}

	/** Each block becomes a kind of its own, unless it is the same as the last one. */
	private long readMany(PackedBlocks section, int there, int count, int first, byte far) {
		long row = 0;
		int last = -1;
		for (int i = 0; i < count; i++) {
			int number = section.number(there + i);
			if (number != last) {
				last = number;
				add(section.state(number), far);
			}
			blocks[first + i] = (char) (known - 1);
			row |= cache.lanes[known - 1] << i;
		}
		return row;
	}

	/** @return the number of the kind in here */
	private int add(BlockState state, byte far) {
		if (known == kinds.length) {
			cache.kinds = kinds = Arrays.copyOf(kinds, 2 * known);
			cache.lanes = Arrays.copyOf(cache.lanes, 2 * known);
		}
		var kind = BlockTraits.of(state);
		hasGrass |= kind.grass;
		if (kind.grass && (far & BARE) != 0) {
			kind = BlockTraits.of(NOTHING);
		}
		kinds[known] = (far & FILLED) != 0 ? kind.filled : kind;
		cache.lanes[known] = kinds[known].lanes;
		return known++;
	}

	/** @return whether there is grass in what was read, drawn or not */
	boolean hasGrass() {
		return hasGrass;
	}

	/** @return the index of a block of the section itself */
	static int index(int x, int y, int z) {
		return ((y + BORDER) * SIZE + z + BORDER) * SIZE + x + BORDER;
	}

	/** @return -1 if the block is not in here */
	private int index(BlockPos pos) {
		int x = pos.getX() - minX;
		int y = pos.getY() - minY;
		int z = pos.getZ() - minZ;
		return (x | y | z) < 0 || x >= SIZE || y >= SIZE || z >= SIZE ? -1 : (y * SIZE + z) * SIZE + x;
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		int index = index(pos);
		if (index >= 0) {
			return traits(index).state;
		}
		// Models of mods may look further than any vanilla one
		int x = pos.getX() - minX - BORDER;
		int y = pos.getY() - minY - BORDER;
		int z = pos.getZ() - minZ - BORDER;
		if (Math.min(x, Math.min(y, z)) < -16 || Math.max(x, Math.max(y, z)) >= 32) {
			return NOTHING;
		}
		var section = sections[(((z >> 4) + 1) * 3 + (x >> 4) + 1) * 3 + (y >> 4) + 1];
		return section == null ? NOTHING : section.at((y & 15) << 8 | (z & 15) << 4 | x & 15);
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
		return index < 0 ? level.getBrightness(layer, pos) : brightness(layer, index);
	}

	private int brightness(LightLayer layer, int index) {
		int section = SECTION[index];
		int which = layer == LightLayer.SKY ? section : 27 + section;
		byte[] light = cache.light[which];
		if (light == null) {
			cache.light[which] = light = light(layer, section);
		}
		int place = PLACE[index];
		if (light == MISSING) {
			return level.getBrightness(layer, new BlockPos(minX + index % SIZE, minY + index / (SIZE * SIZE), minZ + index / SIZE % SIZE));
		}
		return light[place >> 1] >> ((place & 1) << 2) & 15;
	}

	/** Like Minecraft's own builders: what the engine publishes is never changed again, only replaced. */
	private byte[] light(LightLayer layer, int section) {
		var position = SectionPos.of((minX + BORDER >> 4) + section / 3 % 3 - 1, (minY + BORDER >> 4) + section % 3 - 1,
				(minZ + BORDER >> 4) + section / 9 - 1);
		var data = level.getLightEngine().getLayerListener(layer).getDataLayerData(position);
		return data == null ? MISSING : data.isDefinitelyHomogenous() ? SharedLight.UNIFORM[data.get(0, 0, 0)] : SharedLight.read(data);
	}

	BlockTraits traits(int index) {
		return kinds[blocks[index]];
	}

	/** Light of a block and how bright it leaves the corners it touches, worked out on first use. */
	long cell(int index) {
		long cell = cells[index];
		return cell != 0 ? cell : look(index);
	}

	static float shade(long cell) {
		return Float.intBitsToFloat((int) (cell >>> 32));
	}

	static long shaded(float shade) {
		return (long) Float.floatToRawIntBits(shade) << 32;
	}

	static boolean isLitByOthers(Class<?> renderer) {
		return ForeignMixins.isIn(renderer, method -> Arrays.asList(method.getParameterTypes()).contains(BlockAndTintGetter.class));
	}

	private long look(int index) {
		var block = traits(index);
		long cell = block.cell;
		if (cell == 0 || LIT_BY_OTHERS) {
			var state = block.state;
			var pos = cache.pos.set(minX + index % SIZE, minY + index / (SIZE * SIZE), minZ + index / SIZE % SIZE);
			cell = KNOWN | LevelRenderer.getLightColor(this, state, pos) & LIGHT
					| shaded(block.air ? 1 : state.getShadeBrightness(this, pos));
			if (block.air || !state.isViewBlocking(this, pos) || state.getLightBlock(this, pos) == 0) {
				cell |= LETS_LIGHT_BY;
			}
		} else if (!block.emissive) {
			cell |= brightness(LightLayer.SKY, index) << 20 | Math.max(brightness(LightLayer.BLOCK, index), block.emission) << 4;
		}
		cells[index] = cell;
		return cell;
	}

	/** @return one bit for each block of the row that there is something to do for. The lowest is the first one of the section */
	int visible(int y, int z) {
		long[] rows = cache.rows;
		int at = (y + BORDER) * SIZE + z + BORDER;
		long row = rows[at];
		long hidden = (row << 1 & row >>> 1 & rows[at - 1] & rows[at + 1] & rows[at - SIZE] & rows[at + SIZE]) >>> SOLID;
		long liquids = row >>> PLAIN & ~(row >>> SOLID) & ROW;
		if (liquids != 0) {
			hidden = hidden & ~liquids | liquids & HiddenLiquids.hidden(wet(at), wet(at - SIZE), wet(at + SIZE), wet(at - 1), wet(at + 1));
		}
		return (int) (~(row >>> AIR | row >>> PLAIN & hidden) >>> BORDER) & 0xFFFF;
	}

	private long wet(int at) {
		long[] wet = cache.wet;
		if (!anyWet) {
			anyWet = true;
			Arrays.fill(wet, 0);
		}
		if (wet[at] == 0) {
			long row = KNOWN_ROW;
			for (int x = 0; x < SIZE; x++) {
				row |= HiddenLiquids.lanes(traits(at * SIZE + x).liquid) << x;
			}
			wet[at] = row;
		}
		return wet[at];
	}

	/** @return one bit for each solid block of the row */
	long solid(int y, int z) {
		return cache.rows[(y + BORDER) * SIZE + z + BORDER] >>> SOLID + BORDER & 0xFFFF;
	}

	/** @return true if six solid neighbours hide the block completely */
	boolean isBuried(int index) {
		return traits(index - SIZE * SIZE).solid && traits(index + SIZE * SIZE).solid && traits(index - 1).solid && traits(index + 1).solid
				&& traits(index - SIZE).solid && traits(index + SIZE).solid;
	}

	/** @return true if no side of the liquid in this block shows */
	boolean isSubmerged(int index) {
		return HiddenLiquids.hidden(traits(index).liquid, traits(index - SIZE * SIZE).liquid, traits(index + SIZE * SIZE).liquid,
				traits(index - SIZE).liquid, traits(index + SIZE).liquid, traits(index - 1).liquid, traits(index + 1).liquid);
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return level.getLightEngine();
	}

	@Override
	public float getShade(Direction direction, boolean shaded) {
		return level.getShade(direction, shaded && !style.shadesItself());
	}

	/** The same without asking the world each time. */
	float shade(PackedQuad quad) {
		return shade(quad.direction, quad.shaded);
	}

	float shade(int direction, boolean isShaded) {
		return cache.shades[2 * direction + (isShaded ? 1 : 0)];
	}

	@Override
	public int getBlockTint(BlockPos pos, ColorResolver resolver) {
		return cache.tint.at(pos, resolver);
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
