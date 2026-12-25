package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/** Shapes and pictures of the interface, in window pixels. */
public final class InterfacePainter {
	private static Program box;
	private static Program still;
	private static Program steel;
	private static Program mark;
	private static Program enlarge;
	private static Program recolor;
	private static DynamicTexture markTexture;
	private static int vertexArray;

	private InterfacePainter() {}

	private static void begin(Program program, float x, float y, float w, float h) {
		var window = Minecraft.getInstance().getWindow();
		begin(program, x, y, w, h, window.getWidth(), window.getHeight());
	}

	/** Gets ready to fill the bound target, whatever size it has. */
	static void begin(Program program) {
		begin(program, 0, 0, 1, 1, 1, 1);
	}

	private static void begin(Program program, float x, float y, float w, float h, float width, float height) {
		if (vertexArray == 0) {
			vertexArray = GL30C.glGenVertexArrays();
		}
		RenderSystem.disableDepthTest();
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		program.use();
		program.set("Box", new float[] {x, y, w, h});
		program.set("Screen", width, height);
		GlStateManager._glBindVertexArray(vertexArray);
	}

	static void end() {
		GL11C.glDrawArrays(GL11C.GL_TRIANGLE_STRIP, 0, 4);
		GlStateManager._glBindVertexArray(0);
		GlStateManager._glUseProgram(0);
		ShaderInstanceAccessor.damascium$setLastProgram(-1);
		BufferUploader.invalidate();
		RenderSystem.enableCull();
		RenderSystem.enableDepthTest();
	}

	private static float[] split(int color) {
		return new float[] {(color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F, (color >>> 24) / 255F};
	}

	public static void box(float x, float y, float w, float h, float radius, int fill, int edge, float edgeWidth) {
		if (box == null) {
			box = Program.interfacePart("box");
		}
		begin(box, x, y, w, h);
		box.set("Radius", Math.min(radius, Math.min(w, h) / 2));
		box.set("Fill", split(fill));
		box.set("Edge", split(edge));
		box.set("EdgeWidth", edgeWidth);
		end();
	}

	public static void still(int texture, float x, float y, float w, float h, float shade) {
		if (still == null) {
			still = Program.interfacePart("still");
		}
		begin(still, x, y, w, h);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(texture);
		still.set("Picture", 0);
		still.set("Shade", shade);
		end();
	}

	/** Fills the bound target with a smaller picture. */
	static void enlarge(int texture) {
		if (enlarge == null) {
			enlarge = Program.interfacePart("enlarge");
		}
		var window = Minecraft.getInstance().getWindow();
		begin(enlarge, 0, 0, window.getWidth(), window.getHeight());
		RenderSystem.disableBlend();
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(texture);
		enlarge.set("Picture", 0);
		end();
	}

	/**
	 * Rewrites the bound target in place. Each pixel is read by nobody but the one that writes it, which is allowed behind a barrier.
	 *
	 * @param picture the texture of the bound target
	 * @param rows mix light of sRGB into other colors
	 * @param curve see recolor.fsh
	 */
	public static void recolor(int picture, Vector4f[] rows, float curve) {
		if (recolor == null) {
			recolor = Program.interfacePart("recolor");
		}
		var window = Minecraft.getInstance().getWindow();
		begin(recolor, 0, 0, window.getWidth(), window.getHeight());
		RenderSystem.disableBlend();
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(picture);
		recolor.set("Picture", 0);
		recolor.set("Rows", rows);
		recolor.set("Curve", curve);
		GL45C.glTextureBarrier();
		end();
	}

	/** The D. Not a letter like elsewhere, because Minecraft can only write after it has loaded. */
	public static void mark(float x, float y, float size, int color) {
		if (mark == null) {
			mark = Program.interfacePart("mark");
			try (var stream = InterfacePainter.class.getResourceAsStream("/assets/damascium/ui/mark.png")) {
				markTexture = new DynamicTexture(NativeImage.read(stream));
				markTexture.setFilter(true, false);
			} catch (IOException failure) {
				throw new IllegalStateException(failure);
			}
		}
		begin(mark, x, y, size, size);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(markTexture.getId());
		mark.set("Picture", 0);
		mark.set("Tint", split(color));
		end();
	}

	/**
	 * @param pixel window pixels per unit
	 * @param blows see steel.fsh
	 */
	public static void steel(float pixel, Vector4f[] blows, float opacity) {
		if (steel == null) {
			steel = Program.interfacePart("steel");
		}
		var window = Minecraft.getInstance().getWindow();
		begin(steel, 0, 0, window.getWidth(), window.getHeight());
		steel.set("Pixel", pixel);
		steel.set("BlowCount", blows.length);
		if (blows.length > 0) {
			steel.set("Blows", blows);
		}
		steel.set("Opacity", opacity);
		end();
	}
}
