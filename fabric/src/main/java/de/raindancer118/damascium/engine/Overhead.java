package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.mixin.ShaderInstanceAccessor;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;

/** What the sky gets without a shader pack: the shine around the sun, and northern lights. */
final class Overhead {
	private static final String SMOKE = "/damascium/shaderpack/shaders/textures/smoke.png";
	private static final int SIZE = 512;
	/** The last mipmap of the noise that night.fsh reads. */
	private static final int SOFTEST = 4;
	private static final int TICKS_PER_DAY = 24000;
	/** So many nights of ten have northern lights. */
	private static final float NIGHTS = 0.6F;
	/** How fast they come when the player walks into the cold, per picture. */
	private static final float SOONER = 0.01F;

	private Program paint;
	private Program show;
	private DynamicTexture smoke;
	private Sheet night;
	private int vertexArray;
	private int turn;
	private float cold;
	private boolean isPainted;

	/**
	 * @param dark how dark the sky is, 0 to 1
	 * @param shine the color of the air in front of the sun
	 * @param sunAt where the sun is, or the moon by night
	 */
	void draw(ClientLevel level, Matrix4f view, Matrix4f projection, float dark, float[] shine, Vector3f sunAt, double seconds) {
		var settings = Settings.get();
		float aurora = dark > 0 && settings.auroras > 0 ? tonight(level, settings.auroras == 2) : 0;
		isPainted = aurora > 0;
		if (!isPainted && shine[0] + shine[1] + shine[2] <= 0) {
			return;
		}
		if (isPainted) {
			paint(level, aurora, seconds);
		}
		if (show == null) {
			show = Program.draw("overhead");
			vertexArray = GL30C.glGenVertexArrays();
		}
		show.use();
		show.set("Unproject", new Matrix4f(projection).mul(view).invert());
		show.set("SunAt", sunAt.x, sunAt.y, sunAt.z);
		show.set("Shine", shine[0], shine[1], shine[2]);
		show.set("Night", 0);
		show.set("Dark", isPainted ? dark : 0);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(isPainted ? night.texture : 0);
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		GlStateManager._glBindVertexArray(vertexArray);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		GlStateManager._glBindVertexArray(0);
		GlStateManager._glUseProgram(0);
		ShaderInstanceAccessor.damascium$setLastProgram(-1);
		BufferUploader.invalidate();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
	}

	/** A new picture, whose sky may never be drawn. */
	void begin() {
		isPainted = false;
	}

	/** @return whether the night sky is there for others to read, too. Some texture is bound in any case */
	boolean show(int unit) {
		if (night == null) {
			night = new Sheet(SIZE, SIZE);
			Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
		}
		BufferTexture.show(unit, GL11C.GL_TEXTURE_2D, night.texture);
		return isPainted;
	}

	/** Goes on with a quarter of the picture. */
	private void paint(ClientLevel level, float aurora, double seconds) {
		if (paint == null) {
			paint = Program.interfacePart("night");
			if (night == null) {
				night = new Sheet(SIZE, SIZE);
			}
			smoke = read();
		}
		night.bind();
		InterfacePainter.begin(paint);
		RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		RenderSystem.activeTexture(GL13C.GL_TEXTURE0);
		RenderSystem.bindTexture(smoke.getId());
		paint.set("Smoke", 0);
		paint.set("Turn", turn++);
		paint.set("Seconds", (float) (seconds % 3600));
		paint.set("Day", (float) (day(level) % 997));
		paint.set("Aurora", aurora);
		InterfacePainter.end();
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
	}

	private static DynamicTexture read() {
		try (var stream = Overhead.class.getResourceAsStream(SMOKE)) {
			var texture = new DynamicTexture(NativeImage.read(stream));
			texture.bind();
			// Minecraft allows a texture without mipmaps neither to have nor to show any
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, SOFTEST);
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LOD, SOFTEST);
			GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
			texture.setFilter(true, true);
			return texture;
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** The night belongs to the day before it. */
	private static long day(ClientLevel level) {
		return Math.floorDiv(level.getDayTime(), TICKS_PER_DAY);
	}

	private float tonight(ClientLevel level, boolean isEverywhere) {
		var eye = BlockPos.containing(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
		float wanted = isEverywhere || level.getBiome(eye).value().coldEnoughToSnow(eye) ? 1 : 0;
		cold = Math.abs(wanted - cold) < SOONER ? wanted : cold + (wanted - cold) * SOONER;
		return cold * strength(day(level));
	}

	/** @return how strong they are, the same for everybody in a world. Most nights have some */
	static float strength(long day) {
		var random = RandomSource.create(day * 341873128712L);
		return random.nextFloat() < NIGHTS ? 0.65F + 0.6F * random.nextFloat() : 0;
	}
}
