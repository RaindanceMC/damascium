package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

/**
 * Shapes and pictures of the interface, in window pixels. They are elements like those of Minecraft, so it draws them together with its own
 * ones and in the order they were asked for.
 */
public final class InterfacePainter {
	private static final int MOST_BLOWS = 16;
	private static final GuiPipeline BOX = GuiPipeline.of(pipeline("box", DefaultVertexFormat.ENTITY));
	private static final GuiPipeline STEEL = GuiPipeline.of(pipeline("steel", DefaultVertexFormat.POSITION_TEX_COLOR, "Sampler0"));
	private static final GuiPipeline STILL = GuiPipeline.of(pipeline("still", DefaultVertexFormat.POSITION_TEX_COLOR, "Sampler0"));

	private static TextureResources mark;
	private static GpuTexture blowsTexture;
	private static GpuTextureView blowsView;
	/** What is in the texture. */
	private static Vector4f[] lastBlows;

	private InterfacePainter() {}

	private static RenderPipeline pipeline(String name, VertexFormat corners, String... samplers) {
		var id = Identifier.fromNamespaceAndPath("damascium", "core/" + name);
		var builder = RenderPipeline.builder().withLocation(id).withVertexShader(id).withFragmentShader(id)
				.withUniform("Projection", UniformType.UNIFORM_BUFFER).withVertexFormat(corners, PrimitiveTopology.QUADS)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
		for (var sampler : samplers) {
			builder.withSampler(sampler);
		}
		return builder.build();
	}

	/** Where something is, in window pixels, and which part of that may be seen. */
	private record Place(float left, float top, float width, float height, float guiScale, ScreenRectangle scissor,
			ScreenRectangle bounds) {
		private static Place of(GuiGraphicsExtractor graphics, float left, float top, float width, float height) {
			float scale = Minecraft.getInstance().getWindow().getGuiScale();
			int x = (int) Math.floor(left / scale);
			int y = (int) Math.floor(top / scale);
			// Minecraft sorts by these, so nothing may stick out
			var bounds = new ScreenRectangle(x, y, (int) Math.ceil((left + width) / scale) - x,
					(int) Math.ceil((top + height) / scale) - y);
			var scissor = graphics.scissorStack.peek();
			return new Place(left, top, width, height, scale, scissor, scissor == null ? bounds : scissor.intersection(bounds));
		}

		/** @param x 0 for the left side and 1 for the right one, like {@code y} from top to bottom */
		private VertexConsumer corner(VertexConsumer to, int x, int y, float z) {
			return to.addVertex((left + x * width) / guiScale, (top + y * height) / guiScale, z);
		}
	}

	/** Looks like what box.fsh draws. */
	private record Box(Place place, float radius, int fill, int edge, int edgeWidth) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer to) {
			corner(to, 0, 0);
			corner(to, 0, 1);
			corner(to, 1, 1);
			corner(to, 1, 0);
		}

		private void corner(VertexConsumer to, int x, int y) {
			place.corner(to, x, y, radius).setColor(fill).setUv((x - 0.5F) * place.width, (y - 0.5F) * place.height)
					.setUv1(Math.round(place.width), Math.round(place.height)).setUv2(edge & 0xFFFF, edge >>> 16)
					.setNormal(edgeWidth / 127F, 0, 0);
		}

		@Override
		public GuiPipeline pipeline() {
			return BOX;
		}

		@Override
		public TextureSetup textureSetup() {
			return TextureSetup.noTexture();
		}

		@Override
		public ScreenRectangle scissorArea() {
			return place.scissor;
		}

		@Override
		public ScreenRectangle bounds() {
			return place.bounds;
		}
	}

	/** A part of a texture. What its coordinates mean is up to the pipeline. */
	private record Picture(GuiPipeline pipeline, TextureSetup textureSetup, Place place, float z, float u0, float v0, float u1, float v1,
			int color) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer to) {
			place.corner(to, 0, 0, z).setUv(u0, v0).setColor(color);
			place.corner(to, 0, 1, z).setUv(u0, v1).setColor(color);
			place.corner(to, 1, 1, z).setUv(u1, v1).setColor(color);
			place.corner(to, 1, 0, z).setUv(u1, v0).setColor(color);
		}

		@Override
		public ScreenRectangle scissorArea() {
			return place.scissor;
		}

		@Override
		public ScreenRectangle bounds() {
			return place.bounds;
		}
	}

	private static TextureSetup texture(GpuTextureView view, FilterMode filter) {
		return TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(filter));
	}

	public static void box(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius, int fill, int edge,
			int edgeWidth) {
		if (w > 0 && h > 0) {
			graphics.guiRenderState
					.addGuiElement(new Box(Place.of(graphics, x, y, w, h), Math.min(radius, Math.min(w, h) / 2), fill, edge, edgeWidth));
		}
	}

	/**
	 * Covers the box with the picture without distorting it.
	 *
	 * @param isUpsideDown whether its first row is at the bottom, as in a target
	 * @param shade 1 for the picture as it is, less for a darker one
	 */
	public static void still(GuiGraphicsExtractor graphics, GpuTextureView picture, boolean isUpsideDown, float x, float y, float w,
			float h, float shade) {
		float width = picture.getWidth(0);
		float height = picture.getHeight(0);
		float zoom = Math.max(w / width, h / height);
		float u = w / zoom / width / 2;
		float v = h / zoom / height / 2 * (isUpsideDown ? -1 : 1);
		int gray = Math.round(shade * 0xFF);
		graphics.guiRenderState.addGuiElement(new Picture(STILL, texture(picture, FilterMode.LINEAR),
				Place.of(graphics, x, y, w, h), 0, 0.5F - u, 0.5F - v, 0.5F + u, 0.5F + v, 0xFF000000 | gray << 16 | gray << 8 | gray));
	}

	/** A part of a block's texture. The last four are texels. */
	public static void block(GuiGraphicsExtractor graphics, TextureAtlasSprite sprite, float x, float y, float w, float h, int left,
			int top,
			int width, int height) {
		var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTexture().textureView();
		float size = sprite.contents().width();
		graphics.guiRenderState.addGuiElement(new Picture(GuiPipeline.TEXTURED, texture(atlas, FilterMode.NEAREST),
				Place.of(graphics, x, y, w, h), 0, sprite.getU(left / size), sprite.getV(top / size), sprite.getU((left + width) / size),
				sprite.getV((top + height) / size), -1));
	}

	/** The D. Not a letter like elsewhere, because Minecraft can only write after it has loaded. */
	public static void mark(GuiGraphicsExtractor graphics, float x, float y, float size, int color) {
		if (mark == null) {
			mark = readMark();
		}
		graphics.guiRenderState.addGuiElement(new Picture(GuiPipeline.TEXTURED, texture(mark.textureView(), FilterMode.LINEAR),
				Place.of(graphics, x, y, size, size), 0, 0, 0, 1, 1, color));
	}

	private static TextureResources readMark() {
		try (var stream = InterfacePainter.class.getResourceAsStream("/assets/damascium/ui/mark.png");
				var image = NativeImage.read(stream);
				// What cannot be seen is black in the file, and would darken the edges
				var white = image.mappedCopy(color -> color | 0xFFFFFF)) {
			return TextureResources.from2dImage(() -> "The mark of Damascium", white);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/**
	 * Fills the window with steel.
	 *
	 * @param pixel window pixels per unit
	 * @param blows see steel.fsh
	 */
	public static void steel(GuiGraphicsExtractor graphics, float pixel, Vector4f[] blows, float opacity) {
		if (!Arrays.equals(blows, lastBlows)) {
			upload(blows);
			lastBlows = blows;
		}
		var window = Minecraft.getInstance().getWindow();
		float x = window.getWidth() / pixel / 2;
		float y = window.getHeight() / pixel / 2;
		graphics.guiRenderState.addGuiElement(new Picture(STEEL, texture(blowsView, FilterMode.NEAREST),
				Place.of(graphics, 0, 0, window.getWidth(), window.getHeight()), blows.length, -x, -y, x, y,
				Math.round(opacity * 0xFF) << 24 | 0xFFFFFF));
	}

	private static void upload(Vector4f[] blows) {
		var device = RenderSystem.getDevice();
		if (blowsTexture == null) {
			blowsTexture = device.createTexture("Hammer blows", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
					GpuFormat.RGBA8, MOST_BLOWS, 1, 1, 1);
			blowsView = device.createTextureView(blowsTexture);
		}
		try (var stack = MemoryStack.stackPush()) {
			var texels = stack.calloc(MOST_BLOWS * 16);
			for (int i = 0; i < blows.length; i++) {
				blows[i].get(i * 16, texels);
			}
			// Minecraft has no format for that yet
			GlStateManager._bindTexture(((GlTexture) blowsTexture).glId());
			GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
			GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
			GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_RGBA32F, MOST_BLOWS, 1, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, texels);
		}
	}
}
