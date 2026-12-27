package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL44C.*;
import static org.lwjgl.opengl.GL45C.glTextureSubImage3D;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.PackProperties;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

/**
 * Writes the blocks around the player into an image of the pack. Usually packs do that themselves with everything that throws a shadow, in
 * every picture anew. Here only what changes is written.
 *
 * <p>A pack asks for it with "damascium.voxels = kinds wakes" in its shaders.properties. Both are images with three sides, the first as
 * R16UI for a {@link VoxelKinds kind} per block. The second has a place for each 8 x 8 x 8 blocks, where 1 stands once something in there
 * is new.
 *
 * <p>For packs with rays there may be three more. With the size of the first and as R32UI: the color of each block and which parts of it
 * are filled, see {@link VoxelLooks#paint}. Likewise as R16UI: the number of its look. The last one has two sides and is RGBA16UI, each
 * look has six places in it, one per side: where in the atlas the texture is, how wide it is, and its color as 5, 6 and 5 bits.
 *
 * <p>All begin anew behind their end, so whatever is in there stays where it is while the player walks: the place of a block is the rest
 * when it is divided by the size.
 */
final class VoxelVolume {
	private static final String KEY = "damascium.voxels";
	private static final int SECTION = 16;
	private static final int PER_SECTION = SECTION * SECTION * SECTION;
	/** Places of the second image in a section, along each side. */
	private static final int WAKES = 2;
	/** How long it may take in each picture, in nanoseconds. A section with blocks costs about 50000. */
	private static final long BUDGET = 500_000;
	/** For the first picture after loading, nobody notices it there but would see light creep in later. */
	private static final long FIRST_BUDGET = 80_000_000;

	/** The one that the last picture was drawn with. */
	private static VoxelVolume current;

	private final Textures.Volume kinds;
	private final Textures.Volume wakes;
	/** These three may be null. */
	private final Textures.Volume paints;
	private final Textures.Volume states;
	private final VoxelLooks looks;
	private final PackIds names;
	private VoxelKinds table;
	// In sections
	private final int wide;
	private final int high;
	private final int deep;
	/** Those in the middle first. */
	private final int[][] order;
	private final LevelChunk[] chunks;
	private final boolean[] stale;
	private final int[] first = new int[3];
	private int left;
	/** Both null before the first picture. */
	private ShortBuffer pixels;
	private ShortBuffer numbers;
	private IntBuffer colors;
	private ByteBuffer awake;

	/** Null if the pack does not want it. */
	static VoxelVolume of(PackProperties properties, Textures textures, PackIds names) {
		String wish = properties.text(KEY);
		if (wish == null || wish.isBlank()) {
			return null;
		}
		String[] images = wish.trim().split("\\s+");
		if (images.length < 2) {
			throw new PackException(KEY + " needs two images, for kinds and for wakes");
		}
		return new VoxelVolume(Arrays.stream(images).map(textures::volume).toArray(Textures.Volume[]::new), names);
	}

	private VoxelVolume(Textures.Volume[] images, PackIds names) {
		kinds = images[0];
		wakes = images[1];
		paints = images.length > 2 ? images[2] : null;
		states = images.length > 3 ? images[3] : null;
		looks = images.length > 4 ? new VoxelLooks(images[4]) : null;
		this.names = names;
		wide = kinds.width() / SECTION;
		high = kinds.height() / SECTION;
		deep = kinds.depth() / SECTION;
		order = order(wide, high, deep);
		chunks = new LevelChunk[wide * deep];
		stale = new boolean[wide * high * deep];
		Arrays.fill(first, Integer.MIN_VALUE);
	}

	private static int[][] order(int wide, int high, int deep) {
		List<int[]> all = new ArrayList<>();
		for (int y = 0; y < high; y++) {
			for (int z = 0; z < deep; z++) {
				for (int x = 0; x < wide; x++) {
					all.add(new int[] {x, y, z});
				}
			}
		}
		all.sort(Comparator.comparingDouble(at -> Mth.lengthSquared(at[0] - (wide - 1) / 2.0, at[1] - (high - 1) / 2.0,
				at[2] - (deep - 1) / 2.0)));
		return all.toArray(int[][]::new);
	}

	/** The place of a section in a volume of this size. */
	static int slot(int section, int size) {
		return Math.floorMod(section, size);
	}

	/** The first section of a volume of this size, the camera is in the middle of it or at most 8 blocks away. */
	static int first(double camera, int size) {
		return Mth.floor(camera / SECTION + 0.5) - size / 2;
	}

	/** A block changed. */
	static void changed(BlockPos pos) {
		if (current != null) {
			current.markStale(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()),
					SectionPos.blockToSectionCoord(pos.getZ()));
		}
	}

	/** A chunk came. If there was one before, Minecraft keeps the object and only fills it anew. */
	static void arrived(ChunkPos pos) {
		if (current != null) {
			current.markColumnStale(pos.x, pos.z);
		}
	}

	private void markColumnStale(int x, int z) {
		for (int y = first[1]; y < first[1] + high; y++) {
			markStale(x, y, z);
		}
	}

	private void markStale(int x, int y, int z) {
		if (x < first[0] || x >= first[0] + wide || y < first[1] || y >= first[1] + high || z < first[2] || z >= first[2] + deep) {
			return;
		}
		int index = index(slot(x, wide), slot(y, high), slot(z, deep));
		if (!stale[index]) {
			stale[index] = true;
			left++;
		}
	}

	private int index(int x, int y, int z) {
		return (y * deep + z) * wide + x;
	}

	/** Blocks have got other numbers, or there is no world any more. Everything is read again before the next picture. */
	void forget() {
		current = null;
		// They would keep the whole world
		Arrays.fill(chunks, null);
	}

	/** Blocks have got other textures, or the same ones at other places of the atlas. */
	void forgetTextures() {
		forget();
		if (looks != null) {
			looks.forget();
		}
	}

	private void begin() {
		current = this;
		table = new VoxelKinds(names);
		Arrays.fill(first, Integer.MIN_VALUE);
		Arrays.fill(stale, false);
		left = 0;
		if (pixels == null) {
			pixels = MemoryUtil.memAllocShort(PER_SECTION);
			numbers = MemoryUtil.memAllocShort(PER_SECTION);
			colors = MemoryUtil.memAllocInt(PER_SECTION);
			awake = MemoryUtil.memAlloc(WAKES * WAKES * WAKES);
			for (int i = 0; i < awake.capacity(); i++) {
				awake.put(i, (byte) 1);
			}
		}
	}

	/** Once per picture, before the first program. */
	void update(Vec3 camera) {
		boolean isFirst = current != this;
		if (isFirst) {
			begin();
		}
		follow(first(camera.x, wide), first(camera.y, high), first(camera.z, deep));
		findNewChunks();
		if (left == 0) {
			return;
		}
		glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
		glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
		glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
		glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
		glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
		glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
		long end = System.nanoTime() + (isFirst ? FIRST_BUDGET : BUDGET);
		for (int[] at : order) {
			int x = first[0] + at[0];
			int y = first[1] + at[1];
			int z = first[2] + at[2];
			int index = index(slot(x, wide), slot(y, high), slot(z, deep));
			if (stale[index]) {
				stale[index] = false;
				left--;
				write(x, y, z);
				if (left == 0 || System.nanoTime() > end) {
					break;
				}
			}
		}
	}

	/** Whatever comes into the volume has to be written. */
	private void follow(int x, int y, int z) {
		if (first[0] == x && first[1] == y && first[2] == z) {
			return;
		}
		long[] before = {first[0], first[1], first[2]};
		first[0] = x;
		first[1] = y;
		first[2] = z;
		int fresh = 0;
		for (int[] at : order) {
			boolean isNew = isOutside(x + at[0] - before[0], wide) || isOutside(y + at[1] - before[1], high)
					|| isOutside(z + at[2] - before[2], deep);
			if (isNew) {
				markStale(x + at[0], y + at[1], z + at[2]);
				fresh++;
			}
		}
		if (fresh == order.length) {
			// After a jump it takes seconds until all is written, and lava from there would glow in the sky here
			empty(kinds, GL_UNSIGNED_SHORT);
			if (looks != null) {
				empty(paints, GL_UNSIGNED_INT);
			}
		}
	}

	private static void empty(Textures.Volume image, int type) {
		glClearTexImage(image.texture().getAsInt(), 0, GL_RED_INTEGER, type, (int[]) null);
	}

	private static boolean isOutside(long place, int size) {
		return place < 0 || place >= size;
	}

	private void findNewChunks() {
		var source = Minecraft.getInstance().level.getChunkSource();
		for (int z = first[2]; z < first[2] + deep; z++) {
			for (int x = first[0]; x < first[0] + wide; x++) {
				int column = slot(z, deep) * wide + slot(x, wide);
				var chunk = source.getChunk(x, z, false);
				if (chunks[column] != chunk) {
					chunks[column] = chunk;
					markColumnStale(x, z);
				}
			}
		}
	}

	private void write(int x, int y, int z) {
		int toX = slot(x, wide);
		int toY = slot(y, high);
		int toZ = slot(z, deep);
		var section = section(chunks[toZ * wide + toX], y);
		if (section == null || section.hasOnlyAir()) {
			clear(kinds, GL_UNSIGNED_SHORT, toX, toY, toZ);
			if (looks != null) {
				clear(paints, GL_UNSIGNED_INT, toX, toY, toZ);
			}
		} else {
			read(section, x, y, z);
			glTextureSubImage3D(kinds.texture().getAsInt(), 0, toX * SECTION, toY * SECTION, toZ * SECTION, SECTION, SECTION, SECTION,
					GL_RED_INTEGER, GL_UNSIGNED_SHORT, pixels);
			if (looks != null) {
				glTextureSubImage3D(paints.texture().getAsInt(), 0, toX * SECTION, toY * SECTION, toZ * SECTION, SECTION, SECTION, SECTION,
						GL_RED_INTEGER, GL_UNSIGNED_INT, colors);
				glTextureSubImage3D(states.texture().getAsInt(), 0, toX * SECTION, toY * SECTION, toZ * SECTION, SECTION, SECTION, SECTION,
						GL_RED_INTEGER, GL_UNSIGNED_SHORT, numbers);
			}
		}
		glTextureSubImage3D(wakes.texture().getAsInt(), 0, toX * WAKES, toY * WAKES, toZ * WAKES, WAKES, WAKES, WAKES, GL_RED_INTEGER,
				GL_UNSIGNED_BYTE, awake);
	}

	private static void clear(Textures.Volume image, int type, int x, int y, int z) {
		glClearTexSubImage(image.texture().getAsInt(), 0, x * SECTION, y * SECTION, z * SECTION, SECTION, SECTION, SECTION, GL_RED_INTEGER,
				type, (int[]) null);
	}

	private void read(LevelChunkSection section, int x, int y, int z) {
		var level = Minecraft.getInstance().level;
		var states = section.getStates();
		var pos = new BlockPos.MutableBlockPos();
		int at = 0;
		for (int blockZ = 0; blockZ < SECTION; blockZ++) {
			for (int blockY = 0; blockY < SECTION; blockY++) {
				for (int blockX = 0; blockX < SECTION; blockX++) {
					var state = states.get(blockX, blockY, blockZ);
					pixels.put(at, table.of(state));
					if (looks != null) {
						pos.set(x * SECTION + blockX, y * SECTION + blockY, z * SECTION + blockZ);
						numbers.put(at, (short) looks.number(state));
						colors.put(at, looks.paint(state, level, pos));
					}
					at++;
				}
			}
		}
	}

	/** Null if there is none. */
	private static LevelChunkSection section(LevelChunk chunk, int y) {
		if (chunk == null) {
			return null;
		}
		int index = chunk.getSectionIndexFromSectionY(y);
		return index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);
	}

	void delete() {
		if (current == this) {
			current = null;
		}
		MemoryUtil.memFree(pixels);
		MemoryUtil.memFree(numbers);
		MemoryUtil.memFree(colors);
		MemoryUtil.memFree(awake);
	}
}
