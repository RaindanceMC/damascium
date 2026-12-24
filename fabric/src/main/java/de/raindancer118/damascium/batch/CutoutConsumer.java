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
 * Takes a type that blends, but whose texture has no half-transparent pixels. An opaque body part then covers what is behind it
 * like any solid surface does, so it needs no sorting. Whoever writes vertices may make them see-through, those stay in order.
 */
final class CutoutConsumer implements VertexConsumer, PartSink {
	/** Shaders that do nothing to alpha but multiply it: a pixel that was opaque stays so, and one without any is left out. */
	private static final Set<String> SHADERS = Set.of("rendertype_entity_translucent", "rendertype_entity_translucent_cull");

	private final Batches batches;
	private final RenderType type;
	private final ResourceLocation texture;
	/** Stands for the solid parts, which get batches of their own. */
	final Object solid = new Object();
	private int asked;
	private boolean chooses;
	/** Where the vertices go until the next part. A quad must not end up in two buffers. */
	private BufferBuilder vertices;

	CutoutConsumer(Batches batches, RenderType type) {
		this.batches = batches;
		this.type = type;
		texture = texture(type);
	}

	/** Without looking at the texture or the shader, which may be others later. */
	static boolean couldBeSolid(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType known) || type.format() != DefaultVertexFormat.NEW_ENTITY
				|| texture(type) == null) {
			return false;
		}
		var state = known.state();
		return state.transparencyState == RenderStateShard.TRANSLUCENT_TRANSPARENCY
				&& state.depthTestState == RenderStateShard.LEQUAL_DEPTH_TEST
				&& state.writeMaskState == RenderStateShard.COLOR_DEPTH_WRITE && state.colorLogicState == RenderStateShard.NO_COLOR_LOGIC;
	}

	/** @return null unless it is a single one whose pixels are never mixed */
	private static ResourceLocation texture(RenderType type) {
		return type instanceof RenderType.CompositeRenderType known
				&& known.state().textureState instanceof RenderStateShard.TextureStateShard single && !single.blur && !single.mipmap
						? single.texture.orElse(null)
						: null;
	}

	/**
	 * Somebody wants to draw.
	 * @return false if the texture or the shader does not allow anything solid at the moment
	 */
	boolean begin() {
		vertices = null;
		// Everything is drawn together in the end, so what counts is the same for all of it
		if (asked != batches.round()) {
			asked = batches.round();
			chooses = isSharp();
		}
		return chooses;
	}

	private boolean isSharp() {
		var shader = ((RenderType.CompositeRenderType) type).state().shaderState.shader;
		return RenderSystem.getShaderColor()[3] == 1.0F && shader.isPresent() && shader.get().get() instanceof ShaderInstance current
				&& SHADERS.contains(current.getName()) && PartShaders.isMinecrafts(current)
				&& CutoutTextures.is(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
	}

	@Override
	public boolean damascium$add(PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite) {
		if (color >>> 24 != 255 || sprite != null || !batches.solid(type, solid).damascium$add(pose, part, light, overlay, color, null)) {
			return false;
		}
		vertices = null;
		return true;
	}

	private BufferBuilder vertices() {
		if (vertices == null) {
			vertices = batches.blended(type);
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
	public void damascium$accept(RenderType type, boolean strict, boolean solid) {}

	@Override
	public void damascium$enter(int thing) {}

	@Override
	public boolean damascium$takesParts() {
		return false;
	}

	@Override
	public void damascium$append(Recording.Strip strip, float x, float y, float z) {
		throw new UnsupportedOperationException();
	}

	@Override
	public PartBatch damascium$giveParts() {
		return null;
	}

	@Override
	public void damascium$drawParts() {}
}
