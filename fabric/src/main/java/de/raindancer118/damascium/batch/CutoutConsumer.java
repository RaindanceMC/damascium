package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * Separates the opaque body parts of a render type that blends, but whose texture has no half-transparent pixels, like most player skins.
 * Such a part covers what is behind it like any solid surface does, so it needs no sorting. Single vertices may be see-through, so they
 * stay in their order. Lemma 6 of docs/PROOF.md.
 */
final class CutoutConsumer implements VertexConsumer, PartSink {
	/** Shaders that only multiply the alpha. A pixel that was opaque stays so, and one without any alpha is left out. */
	private static final Set<String> SHADERS = Set.of("rendertype_entity_translucent", "rendertype_entity_translucent_cull");

	private final Batches batches;
	private final RenderType type;
	private final ResourceLocation texture;
	/** Stands for the opaque parts in the order of {@link Batches}, where they get batches of their own. */
	final Object solidKey = new Object();
	/** The round for which {@link #canSeparate} was found out. */
	private int checkedRound;
	private boolean canSeparate;
	/** Where the vertices go until the next part, because a quad must not end up in two buffers. Null before the first vertex. */
	private BufferBuilder vertices;

	CutoutConsumer(Batches batches, RenderType type) {
		this.batches = batches;
		this.type = type;
		texture = texture(type);
	}

	/** @return whether it is worth asking {@link #startPart}. Says nothing about the texture and the shader, which may be others later. */
	static boolean couldBeSolid(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType composite) || type.format() != DefaultVertexFormat.NEW_ENTITY
				|| texture(type) == null) {
			return false;
		}
		var state = composite.state();
		return state.transparencyState == RenderStateShard.TRANSLUCENT_TRANSPARENCY
				&& state.depthTestState == RenderStateShard.LEQUAL_DEPTH_TEST
				&& state.writeMaskState == RenderStateShard.COLOR_DEPTH_WRITE && state.colorLogicState == RenderStateShard.NO_COLOR_LOGIC;
	}

	/** @return null unless the type has a single texture whose pixels are never mixed */
	private static ResourceLocation texture(RenderType type) {
		return type instanceof RenderType.CompositeRenderType composite
				&& composite.state().textureState instanceof RenderStateShard.TextureStateShard single && !single.blur && !single.mipmap
						? single.texture.orElse(null)
						: null;
	}

	/**
	 * Has to be called before somebody draws.
	 *
	 * @return false if the texture or the shader does not allow anything opaque at the moment
	 */
	boolean startPart() {
		vertices = null;
		// Everything of a round is drawn together in the end, so the answer is the same for all of it
		if (checkedRound != batches.round()) {
			checkedRound = batches.round();
			canSeparate = keepsOpaquePixels();
		}
		return canSeparate;
	}

	/** @return whether shader, colour and texture leave every pixel either opaque or out */
	private boolean keepsOpaquePixels() {
		var shader = ((RenderType.CompositeRenderType) type).state().shaderState.shader;
		return RenderSystem.getShaderColor()[3] == 1.0F && shader.isPresent() && shader.get().get() instanceof ShaderInstance current
				&& SHADERS.contains(current.getName()) && PartShaders.isVanilla(current)
				&& CutoutTextures.isCutout(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
	}

	@Override
	public boolean damascium$add(PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite) {
		if (color >>> 24 != 255 || sprite != null
				|| !batches.solidSink(type, solidKey).damascium$add(pose, part, light, overlay, color, null)) {
			return false;
		}
		vertices = null;
		return true;
	}

	private BufferBuilder vertices() {
		if (vertices == null) {
			vertices = batches.blendedBuffer(type);
		}
		return vertices;
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		return vertices().addVertex(x, y, z);
	}

	@Override
	public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY,
			float normalZ) {
		vertices().addVertex(x, y, z, color, u, v, overlay, light, normalX, normalY, normalZ);
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		return vertices().setColor(red, green, blue, alpha);
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		return vertices().setUv(u, v);
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return vertices().setUv1(u, v);
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		return vertices().setUv2(u, v);
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return vertices().setNormal(x, y, z);
	}

	@Override
	public void damascium$enableParts(RenderType type, boolean strict, boolean solid) {}

	@Override
	public void damascium$beginThing(int thing) {}

	@Override
	public boolean damascium$canAddParts() {
		return false;
	}

	@Override
	public void damascium$append(Recording.Strip strip, float x, float y, float z) {
		throw new UnsupportedOperationException();
	}

	@Override
	public PartBatch damascium$takePartBatch() {
		return null;
	}

	@Override
	public void damascium$drawParts() {}
}
