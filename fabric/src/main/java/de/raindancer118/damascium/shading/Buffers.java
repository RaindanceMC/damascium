package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.PackProperties;
import de.raindancer118.damascium.shaders.TextureFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * The color buffers of a pack. A buffer has two textures as soon as a program reads what it writes, they swap their roles then. Buffers
 * that no program names do not exist.
 */
final class Buffers {
	/** What a program draws into: a framebuffer with one or more of the color buffers. */
	final class Surface {
		private final int[] buffers;
		/** By buffer, which of the two textures is drawn into. */
		final boolean[] second;
		/** Null without a depth test. */
		private final IntSupplier depth;
		/** The second one for every other picture, if one of the buffers swaps its textures then. */
		private final int[] ids = new int[2];
		int width;
		int height;

		private Surface(int[] buffers, boolean[] second, IntSupplier depth) {
			this.buffers = buffers;
			this.second = second;
			this.depth = depth;
		}

		/** Whether all of its buffers are as large as the screen. */
		boolean isWhole() {
			return Arrays.stream(buffers).noneMatch(sizes::containsKey);
		}

		int id() {
			return ids[areSwapped ? 1 : 0];
		}

		private void create() {
			boolean before = areSwapped;
			areSwapped = false;
			ids[0] = createFramebuffer();
			areSwapped = true;
			ids[1] = Arrays.stream(buffers).anyMatch(buffer -> swaps[buffer]) ? createFramebuffer() : ids[0];
			areSwapped = before;
		}

		private int createFramebuffer() {
			int id = glCreateFramebuffers();
			var drawn = new int[buffers.length];
			for (int i = 0; i < buffers.length; i++) {
				glNamedFramebufferTexture(id, GL_COLOR_ATTACHMENT0 + i, texture(buffers[i], second[buffers[i]]), 0);
				drawn[i] = GL_COLOR_ATTACHMENT0 + i;
			}
			glNamedFramebufferDrawBuffers(id, drawn);
			if (buffers.length > 0) {
				width = widths[buffers[0]];
				height = heights[buffers[0]];
			}
			if (depth != null) {
				glNamedFramebufferTexture(id, GL_DEPTH_ATTACHMENT, depth.getAsInt(), 0);
			}
			int state = glCheckNamedFramebufferStatus(id, GL_FRAMEBUFFER);
			if (state != GL_FRAMEBUFFER_COMPLETE) {
				throw new PackException(
						"The driver cannot draw into " + name + " " + Arrays.toString(buffers) + ": " + Integer.toHexString(state));
			}
			return id;
		}
	}

	/**
	 * What another version of the same pack leaves for the next picture.
	 * @param second 0 if there was only one texture
	 */
	private record Past(int width, int height, int first, int second) {}

	private static final float[] WHITE = {1, 1, 1, 1};
	/** Black, and without any alpha. */
	private static final float[] NOTHING = new float[4];

	private final String name;
	private final Directives.Buffer[] wishes;
	private final Map<Integer, PackProperties.Size> sizes;
	private final boolean[] used;
	/** Which ones need two textures. */
	private final boolean[] hasBoth;
	private final boolean[] hasMipmaps;
	/** Which ones swap their textures after each picture instead of copying the second into the first. */
	private final boolean[] swaps;
	/** Null until {@link #skipUnseen}. */
	private BufferLeftovers leftovers;
	/** Whether the textures of {@link #swaps} have swapped their roles right now. */
	private boolean areSwapped;
	private final int[][] textures;
	/** One for each texture, only to clear it. The graphics card has a shortcut for that, but not for clearing a texture directly. */
	private final int[][] framebuffers;
	/** By texture and buffer, whether there is something in it that the next picture may want to see. */
	private final boolean[][] isKept;
	/** By buffer, null for those that begin empty. */
	private final Past[] past;
	final int[] widths;
	final int[] heights;
	private final List<Surface> surfaces = new ArrayList<>();
	/** Whose smaller sizes are used right now: twice the number of the buffer, plus one for its second texture. */
	private final List<Integer> filtered = new ArrayList<>();

	Buffers(String name, Directives.Buffer[] wishes, Map<Integer, PackProperties.Size> sizes) {
		this.name = name;
		this.wishes = wishes;
		this.sizes = sizes;
		int count = wishes.length;
		used = new boolean[count];
		hasBoth = new boolean[count];
		hasMipmaps = new boolean[count];
		swaps = new boolean[count];
		textures = new int[2][count];
		framebuffers = new int[2][count];
		isKept = new boolean[2][count];
		past = new Past[count];
		widths = new int[count];
		heights = new int[count];
	}

	int count() {
		return wishes.length;
	}

	boolean isUsed(int buffer) {
		return used[buffer];
	}

	TextureFormat format(int buffer) {
		return wishes[buffer].format;
	}

	void use(int buffer) {
		used[buffer] = true;
	}

	/** The buffer needs both of its textures. */
	void useBoth(int buffer) {
		used[buffer] = true;
		hasBoth[buffer] = true;
	}

	void needMipmaps(int buffer) {
		used[buffer] = true;
		hasMipmaps[buffer] = true;
	}

	/** @param second by buffer, which of the two textures is drawn into */
	Surface surface(int[] buffers, boolean[] second, IntSupplier depth) {
		for (int buffer : buffers) {
			if (buffer >= count()) {
				throw new PackException("There is no " + name + buffer);
			}
			use(buffer);
		}
		var surface = new Surface(buffers, second.clone(), depth);
		surfaces.add(surface);
		return surface;
	}

	/** @param second which of its textures, a buffer with only one always answers with that */
	int texture(int buffer, boolean second) {
		return textures[hasBoth[buffer] && second != (areSwapped && swaps[buffer]) ? 1 : 0][buffer];
	}

	private int textureCount(int buffer) {
		return hasBoth[buffer] ? 2 : 1;
	}

	/**
	 * Leaves out clears and copies that nobody would see. Before {@link #create}.
	 *
	 * @param second where the picture ends
	 */
	void skipUnseen(BufferLeftovers leftovers, boolean[] second) {
		this.leftovers = leftovers;
		for (int i = 0; i < count(); i++) {
			swaps[i] = hasBoth[i] && second[i] && !wishes[i].clear && leftovers.canSwap(i);
		}
	}

	/** Before {@link #create}: takes over what is kept from one picture to the next. */
	void continueFrom(Buffers before) {
		for (int i = 0; i < Math.min(count(), before.count()); i++) {
			boolean isAlike = used[i] && before.used[i] && format(i).equals(before.format(i)) && hasMipmaps[i] == before.hasMipmaps[i];
			if (isAlike && !wishes[i].clear && !before.wishes[i].clear) {
				past[i] = before.release(i);
			}
		}
	}

	/** Nobody deletes these textures any more. */
	private Past release(int buffer) {
		var released = new Past(widths[buffer], heights[buffer], texture(buffer, false), hasBoth[buffer] ? texture(buffer, true) : 0);
		textures[0][buffer] = 0;
		textures[1][buffer] = 0;
		return released;
	}

	void create(int width, int height) {
		create(width, height, new BitSet(), width, height);
	}

	/**
	 * Again for each new size. What is kept from one picture to the next stays wherever its size does, like a picture of the sky that is
	 * only drawn bit by bit.
	 *
	 * @param enlarged the buffers whose size goes by the window
	 */
	void create(int width, int height, BitSet enlarged, int windowWidth, int windowHeight) {
		for (int i = 0; i < count(); i++) {
			if (textures[0][i] != 0 && !wishes[i].clear) {
				past[i] = release(i);
			}
		}
		deleteTextures();
		for (int i = 0; i < count(); i++) {
			if (used[i]) {
				var size = sizes.get(i);
				int fullWidth = enlarged.get(i) ? windowWidth : width;
				int fullHeight = enlarged.get(i) ? windowHeight : height;
				widths[i] = size == null ? fullWidth : size.width(fullWidth);
				heights[i] = size == null ? fullHeight : size.height(fullHeight);
				createTextures(i);
			}
		}
		deletePast();
		for (var surface : surfaces) {
			surface.create();
			if (surface.buffers.length == 0) {
				surface.width = width;
				surface.height = height;
			}
		}
	}

	private void createTextures(int buffer) {
		var kept = past[buffer];
		if (kept != null && kept.width == widths[buffer] && kept.height == heights[buffer]) {
			textures[0][buffer] = kept.first;
			textures[1][buffer] = hasBoth[buffer] ? kept.second : 0;
			past[buffer] = hasBoth[buffer] ? null : new Past(0, 0, 0, kept.second);
			areSwapped = false;
		} else {
			// Before the new ones need room
			deletePast(buffer);
		}
		for (int side = 0; side < textureCount(buffer); side++) {
			isKept[side][buffer] = textures[side][buffer] != 0;
			if (isKept[side][buffer]) {
				GlTextures.setSampling(textures[side][buffer], filter(buffer));
			} else {
				textures[side][buffer] = createTexture(buffer);
			}
			framebuffers[side][buffer] = glCreateFramebuffers();
			glNamedFramebufferTexture(framebuffers[side][buffer], GL_COLOR_ATTACHMENT0, textures[side][buffer], 0);
		}
	}

	private int createTexture(int buffer) {
		int texture = glCreateTextures(GL_TEXTURE_2D);
		int levels = hasMipmaps[buffer] ? GlTextures.mipmapLevels(Math.max(widths[buffer], heights[buffer])) : 1;
		glTextureStorage2D(texture, levels, GlTextures.sizedFormat(format(buffer)), widths[buffer], heights[buffer]);
		GlTextures.setSampling(texture, filter(buffer));
		return texture;
	}

	private int filter(int buffer) {
		return format(buffer).integer || wishes[buffer].nearest ? GL_NEAREST : GL_LINEAR;
	}

	/**
	 * Empties what the pack wants to be empty at the start of a picture, as far as anybody would see it.
	 *
	 * @param isFresh whether the textures are new, then all of them are emptied that hold nothing from before
	 * @param fog null for the buffers of the shadow
	 */
	void clear(boolean isFresh, float[] fog) {
		for (int i = 0; i < count(); i++) {
			if (!used[i] || !isFresh && !wishes[i].clear) {
				continue;
			}
			float[] color = clearColor(i, fog);
			for (int side = 0; side < textureCount(i); side++) {
				if (isFresh ? !isKept[side][i] : leftovers == null || leftovers.areSeen(i, side == 1)) {
					clear(framebuffers[side][i], format(i), color);
				}
			}
		}
	}

	private float[] clearColor(int buffer, float[] fog) {
		if (wishes[buffer].clearColor != null) {
			return wishes[buffer].clearColor;
		}
		if (fog == null || buffer == 1) {
			return WHITE;
		}
		return buffer == 0 ? fog : NOTHING;
	}

	private static void clear(int framebuffer, TextureFormat format, float[] color) {
		if (!format.integer) {
			glClearNamedFramebufferfv(framebuffer, GL_COLOR, 0, color);
			return;
		}
		var whole = new int[] {(int) color[0], (int) color[1], (int) color[2], (int) color[3]};
		if (format.name().endsWith("UI")) {
			glClearNamedFramebufferuiv(framebuffer, GL_COLOR, 0, whole);
		} else {
			glClearNamedFramebufferiv(framebuffer, GL_COLOR, 0, whole);
		}
	}

	/** Calculates the smaller sizes of a texture. Until {@link #resetFilters} programs can see them. */
	void makeMipmaps(int buffer, boolean second) {
		int texture = texture(buffer, second);
		glGenerateTextureMipmap(texture);
		glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, format(buffer).integer ? GL_NEAREST_MIPMAP_NEAREST : GL_LINEAR_MIPMAP_LINEAR);
		filtered.add(buffer * 2 + (texture == textures[1][buffer] ? 1 : 0));
	}

	/** All textures are read at their full size again. */
	void resetFilters() {
		for (int one : filtered) {
			glTextureParameteri(textures[one % 2][one / 2], GL_TEXTURE_MIN_FILTER, filter(one / 2));
		}
		filtered.clear();
	}

	/**
	 * At the end of the picture everything that the next one wants to read has to be back in the first texture. The other buffers do not
	 * need it, {@link #clear} empties both of their textures.
	 *
	 * @param second where the picture has ended
	 */
	void endPicture(boolean[] second) {
		areSwapped = !areSwapped;
		for (int i = 0; i < count(); i++) {
			if (second[i] && hasBoth[i] && !wishes[i].clear && !swaps[i]) {
				GlTextures.copy(textures[1][i], textures[0][i], widths[i], heights[i]);
			}
		}
	}

	void delete() {
		deleteTextures();
		deletePast();
	}

	private void deletePast() {
		for (int i = 0; i < past.length; i++) {
			deletePast(i);
		}
	}

	private void deletePast(int buffer) {
		if (past[buffer] != null) {
			glDeleteTextures(past[buffer].first);
			glDeleteTextures(past[buffer].second);
			past[buffer] = null;
		}
	}

	private void deleteTextures() {
		for (int side = 0; side < 2; side++) {
			glDeleteTextures(textures[side]);
			glDeleteFramebuffers(framebuffers[side]);
			Arrays.fill(textures[side], 0);
			Arrays.fill(framebuffers[side], 0);
		}
		for (var surface : surfaces) {
			glDeleteFramebuffers(surface.ids);
			Arrays.fill(surface.ids, 0);
		}
		filtered.clear();
	}
}
