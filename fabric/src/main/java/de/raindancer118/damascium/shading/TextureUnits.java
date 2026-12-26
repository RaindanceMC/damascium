package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.glBindTextureUnit;

import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.PackProperties;
import java.util.Arrays;

/**
 * Every texture of a pack has a texture unit of its own, above the ones that Minecraft uses. So a program learns only once where its
 * textures are, and nothing has to be bound again from draw to draw.
 */
final class TextureUnits {
	/** These three are Minecraft's. */
	static final int ALBEDO = 0;
	static final int OVERLAY = 1;
	static final int LIGHT = 2;
	static final int COLORS = 16;
	/** Programs of the world cannot read the buffers before this one, their names mean the texture of the thing itself there. */
	static final int WORLD_COLORS = 4;
	static final int DEPTHS = 32;
	static final int SHADOW_DEPTHS = 35;
	/** The same textures again, but read with a comparison. */
	static final int SHADOW_COMPARED = 37;
	static final int SHADOW_COLORS = 39;
	static final int NOISE = 47;
	static final int CENTER_DEPTH = 48;
	static final int NORMALS = 49;
	static final int SPECULAR = 50;
	static final int WHITE = 51;
	/** Of Distant Horizons, with and without what is translucent. */
	static final int DISTANT_DEPTHS = 52;
	/** What the terrain of Minecraft has drawn before its colors, for programs of Distant Horizons. */
	static final int NEAR_DEPTH = 54;
	/** Which face of far terrain is in front, see {@link DistantTerrain}. */
	static final int MARKS = 55;
	static final int CUSTOM = 56;
	/** What OpenGL 4.5 promises. */
	static final int COUNT = 80;

	/** By unit, -1 for an unknown one. */
	private final int[] bound = new int[COUNT];

	TextureUnits() {
		forget();
	}

	/** After textures were deleted, because their numbers come back for others. */
	void forget() {
		Arrays.fill(bound, -1);
	}

	/** Whether the same is in there from the shadow to the end of the picture. */
	static boolean isSteady(int unit) {
		return unit == ALBEDO || unit == LIGHT || unit >= SHADOW_DEPTHS && unit <= WHITE && unit != CENTER_DEPTH;
	}

	static boolean isOfShadow(int unit) {
		return unit >= SHADOW_DEPTHS && unit < NOISE;
	}

	/** Only tells the driver if another one was there. */
	void bind(int unit, int texture) {
		if (bound[unit] != texture) {
			bound[unit] = texture;
			glBindTextureUnit(unit, texture);
		}
	}

	/** The number of a color buffer, -1 if the name means something else. */
	static int color(String name) {
		int old = PackProperties.OLD_COLORS.indexOf(name);
		return old >= 0 ? old : numbered(name, "colortex", Directives.COLORS);
	}

	/** The number behind a prefix, -1 if there is none or it is too high. */
	static int numbered(String name, String prefix, int count) {
		if (!name.startsWith(prefix) || name.length() == prefix.length() || name.length() > prefix.length() + 2) {
			return -1;
		}
		int number = 0;
		for (int i = prefix.length(); i < name.length(); i++) {
			char digit = name.charAt(i);
			if (digit < '0' || digit > '9') {
				return -1;
			}
			number = number * 10 + digit - '0';
		}
		return number < count ? number : -1;
	}
}
