package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/**
 * Draws {@link FarTerrain} without a shader pack. It has a depth of its own, because the one of Minecraft ends at four times the render
 * distance. Where terrain nearby covers it, nothing is drawn. See docs/proof/horizon.md, 6.
 */
public final class FarPainter {
	/** In this order. */
	public enum Layer {
		SOLID, PLANTS, CLEAR
	}

	/** Lists what to draw next. */
	public interface Lists {
		/** @param frustum counted from the camera */
		void list(FarTerrain terrain, Layer layer, FrustumIntersection frustum);
	}

	/** Beyond that, 32 bits are enough for a depth of any tile. */
	private static final float NEAR = 4;
	/** Where Minecraft's picture begins. */
	private static final float NEAR_OF_MINECRAFT = 0.05F;
	/** Beyond the texture units Minecraft keeps track of, and used by nobody at the same time. */
	private static final int DEPTH_UNIT = 15;
	/** Next to what {@link FarTerrain} needs. */
	private static final int TEXTURES_BINDING = TerrainPasses.FIRST_STORAGE + 4;
	private static final float[] FARTHEST = {1};

	private final FarTerrain terrain = FarTerrain.get();
	private final Program solid = Program.draw("distant", "DAMASCIUM_LISTED");
	private final Program plants = Program.draw("distant", "PLANTS");
	private final Program clear = Program.draw("distant");
	private final Program begin = Program.draw("seam", "BEGIN");
	private final Program end = Program.draw("seam");
	private final int empty = GL45C.glCreateVertexArrays();
	private final Buffer textures = new Buffer(1 << 13);
	/** The layers of Minecraft change how their texture is looked at, this one always takes the smaller copies. */
	private final int sampler = GL45C.glCreateSamplers();
	private int framebuffer;
	private int depth;
	private int color;
	private int width;
	private int height;

	public FarPainter() {
		GL45C.glSamplerParameteri(sampler, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_LINEAR);
		GL45C.glSamplerParameteri(sampler, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
	}

	/** @return in small steps what compiles the programs, see {@link ProgramPreparation} */
	static List<Runnable> preparation() {
		return List.of(() -> Program.draw("distant", "DAMASCIUM_LISTED"), () -> Program.draw("distant", "PLANTS"),
				() -> Program.draw("distant"), () -> Program.draw("seam", "BEGIN"), () -> Program.draw("seam"));
	}

	public static boolean isPossible() {
		return FarTerrain.isPossible();
	}

	/**
	 * After the opaque terrain nearby is drawn.
	 *
	 * @param reach how many blocks away the last tile may be
	 */
	public void draw(Lists lists, Matrix4f view, Matrix4f projection, Vec3 camera, float reach) {
		if (!DrawTarget.isMain()) {
			return;
		}
		fit();
		var change = change(Minecraft.getInstance().gameRenderer.getDepthFar(), reach);
		var viewpoint = new Viewpoint(view, stretched(projection, change), camera);
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GL30C.glClearBufferfv(GL11C.GL_DEPTH, 0, FARTHEST);
		passDepth(begin, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId(), change);
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		RenderSystem.enableCull();
		RenderSystem.disableBlend();
		Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
		FarTextures.upload(textures);
		GL45C.glBindSampler(0, sampler);
		var frustum = new FrustumIntersection(viewpoint.viewProjection(new Matrix4f()), false);
		lists.list(terrain, Layer.SOLID, frustum);
		terrain.drawVisible(() -> use(solid, viewpoint), view, viewpoint.projection(), camera, depth, width, height, true);
		lists.list(terrain, Layer.PLANTS, frustum);
		// They can be seen from behind as well
		RenderSystem.disableCull();
		terrain.drawAll(() -> use(plants, viewpoint), view, viewpoint.projection(), camera);
		RenderSystem.enableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		lists.list(terrain, Layer.CLEAR, frustum);
		terrain.drawAll(() -> use(clear, viewpoint), view, viewpoint.projection(), camera);
		RenderSystem.disableBlend();
		GL45C.glBindSampler(0, 0);
		Minecraft.getInstance().gameRenderer.lightTexture().turnOffLightLayer();
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		passDepth(end, depth, change);
	}

	/** Uses the picture of Minecraft as it is right now. */
	private void fit() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		if (target.width == width && target.height == height && target.getColorTextureId() == color) {
			return;
		}
		if (framebuffer == 0) {
			framebuffer = GL45C.glCreateFramebuffers();
		}
		GL11C.glDeleteTextures(depth);
		width = target.width;
		height = target.height;
		color = target.getColorTextureId();
		depth = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
		GL45C.glTextureStorage2D(depth, 1, GL30C.GL_DEPTH_COMPONENT32F, width, height);
		GL45C.glTextureParameteri(depth, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
		GL45C.glTextureParameteri(depth, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_COLOR_ATTACHMENT0, color, 0);
		GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_ATTACHMENT, depth, 0);
	}

	/**
	 * What the third row of a projection has to become so that its picture begins and ends elsewhere. That row and the last one of
	 * Minecraft are mixed, whatever else moves the camera.
	 *
	 * @return how much of the third row and how much of the last one
	 */
	static Vector2f change(float far, float reach) {
		float scale = (far + NEAR_OF_MINECRAFT) / (NEAR_OF_MINECRAFT - far);
		float shift = 2 * far * NEAR_OF_MINECRAFT / (NEAR_OF_MINECRAFT - far);
		float newScale = (reach + NEAR) / (NEAR - reach);
		float newShift = 2 * reach * NEAR / (NEAR - reach);
		float part = newShift / shift;
		return new Vector2f(part, part * scale - newScale);
	}

	static Matrix4f stretched(Matrix4f projection, Vector2f change) {
		var third = projection.getRow(2, new Vector4f()).mul(change.x);
		var last = projection.getRow(3, new Vector4f()).mul(change.y);
		return new Matrix4f(projection).setRow(2, third.add(last));
	}

	private void passDepth(Program program, int from, Vector2f change) {
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL11C.GL_ALWAYS);
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(false, false, false, false);
		RenderSystem.disableCull();
		program.use();
		program.set("Depth", DEPTH_UNIT);
		// Back from what the graphics card has made of it, 0 to 1
		program.set("Change", 0.5F / change.x, 0.5F - 0.5F * change.y / change.x);
		BufferTexture.show(DEPTH_UNIT, GL11C.GL_TEXTURE_2D, from);
		TerrainRenderer.bindVertexArray(empty);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		TerrainRenderer.release();
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		RenderSystem.enableCull();
	}

	private int use(Program program, Viewpoint viewpoint) {
		program.use();
		program.set("ViewProjection", viewpoint.viewProjection(new Matrix4f()));
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("ColorModulator", RenderSystem.getShaderColor());
		program.set("Sampler0", 0);
		program.set("Sampler2", 2);
		textures.bindStorage(TEXTURES_BINDING);
		TerrainRenderer.bindMinecraftsTexture(2);
		RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
		TerrainRenderer.bindMinecraftsTexture(0);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		return program.id();
	}
}
