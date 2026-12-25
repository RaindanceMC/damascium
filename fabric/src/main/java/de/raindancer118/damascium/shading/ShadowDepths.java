package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.shaders.Directives;

/**
 * The two depth textures of the shadow map, with everything that throws a shadow and without what is translucent.
 *
 * <p>As long as nothing translucent is on the map both would be the same, and the first one takes the place of the second. See
 * docs/proof/shading.md, 6.
 */
final class ShadowDepths {
	private static final int COUNT = 2;
	private static final float[] FARTHEST = {1};

	private final Directives directives;
	private final TextureUnits units;
	/** Whether the pack asks for comparisons with samplers of its own, a plain sampler never compares then. */
	private final boolean hasSeparateSamplers;
	private final int[] textures = new int[COUNT];
	/** They read the same textures with a comparison. */
	private final int[] comparingSamplers = new int[COUNT];
	/** Only to clear the first texture, see {@link Buffers}. */
	private int clearing;
	private boolean canShare;
	/** Whether the first texture takes the place of the second. */
	private boolean isShared;

	ShadowDepths(Directives directives, TextureUnits units, boolean hasSeparateSamplers) {
		this.directives = directives;
		this.units = units;
		this.hasSeparateSamplers = hasSeparateSamplers;
	}

	/** @param canShare whether no program of the shadow itself reads the second texture */
	void create(boolean canShare) {
		// The two are read in the same way, or one cannot stand for the other
		this.canShare = canShare && directives.shadowDepths[0].isReadLike(directives.shadowDepths[1]);
		for (int i = 0; i < COUNT; i++) {
			create(i, directives.shadowDepths[i]);
		}
		clearing = glCreateFramebuffers();
		glNamedFramebufferTexture(clearing, GL_DEPTH_ATTACHMENT, textures[0], 0);
	}

	private void create(int number, Directives.Buffer wish) {
		int size = directives.shadowResolution;
		int filter = wish.nearest ? GL_NEAREST : GL_LINEAR;
		int smaller = filter;
		if (wish.mipmap) {
			smaller = wish.nearest ? GL_NEAREST_MIPMAP_NEAREST : GL_LINEAR_MIPMAP_LINEAR;
		}
		int texture = textures[number] = glCreateTextures(GL_TEXTURE_2D);
		glTextureStorage2D(texture, wish.mipmap ? GlTextures.mipmapLevels(size) : 1, GL_DEPTH_COMPONENT24, size, size);
		GlTextures.setSampling(texture, smaller, filter);
		glTextureParameteriv(texture, GL_TEXTURE_SWIZZLE_RGBA, new int[] {GL_RED, GL_RED, GL_RED, GL_ONE});
		if (wish.compare && !hasSeparateSamplers) {
			glTextureParameteri(texture, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
		}
		glClearTexImage(texture, 0, GL_DEPTH_COMPONENT, GL_FLOAT, FARTHEST);

		int sampler = comparingSamplers[number] = glCreateSamplers();
		glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, smaller);
		glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, filter);
		glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
		glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		glSamplerParameteri(sampler, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
	}

	/** The texture that the shadow is drawn into, 0 before {@link #create}. */
	int drawn() {
		return textures[0];
	}

	/** The samplers in each picture anew, because Veil clears those of all units. */
	void bind() {
		for (int i = 0; i < COUNT; i++) {
			glBindSampler(TextureUnits.SHADOW_COMPARED + i, comparingSamplers[i]);
		}
		bind(0, textures[0]);
		bind(1, textures[isShared ? 0 : 1]);
	}

	private void bind(int number, int texture) {
		units.bind(TextureUnits.SHADOW_DEPTHS + number, texture);
		units.bind(TextureUnits.SHADOW_COMPARED + number, texture);
	}

	void clear() {
		glClearNamedFramebufferfv(clearing, GL_DEPTH, 0, FARTHEST);
	}

	/**
	 * Before anything translucent is drawn: brings what is there into the second texture.
	 * @param hasTranslucent whether anything translucent may follow
	 */
	void keepSolid(boolean hasTranslucent) {
		isShared = canShare && !hasTranslucent;
		bind(1, textures[isShared ? 0 : 1]);
		if (!isShared) {
			GlTextures.copy(textures[0], textures[1], directives.shadowResolution, directives.shadowResolution);
		}
	}

	/** Once the shadow is done. */
	void makeMipmaps() {
		for (int i = 0; i < COUNT; i++) {
			if (directives.shadowDepths[i].mipmap && !(isShared && i > 0)) {
				glGenerateTextureMipmap(textures[i]);
			}
		}
	}

	void delete() {
		for (int i = 0; i < COUNT; i++) {
			glBindSampler(TextureUnits.SHADOW_COMPARED + i, 0);
		}
		glDeleteTextures(textures);
		glDeleteSamplers(comparingSamplers);
		glDeleteFramebuffers(clearing);
	}
}
