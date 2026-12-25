package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.ARBInstancedArrays;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

/** Draws the rain and snow Minecraft has written, without the empty parts in between. See docs/PROOF.md, lemma 35. */
public final class Rain {
	private static final int CURTAIN = 4;
	private static final int LARGEST = 2048 * 2048;
	/** Minecraft's shader throws away what is below 0.1. */
	private static final int VISIBLE = 26;

	private static final Matrix4f VIEW = new Matrix4f();

	public static boolean on = true;
	private static Rain rain;

	private final Program program = program();
	private final int vertexArray = GL30C.glGenVertexArrays();
	private final int entries = GL15C.glGenBuffers();
	/** By texture, empty for one that Minecraft has to draw. */
	private final Int2ObjectOpenHashMap<Optional<TextureStreaks>> pictures = new Int2ObjectOpenHashMap<>();
	private long memory;
	private long memoryBytes;

	private Rain() {
		TerrainRenderer.bindVertexArray(vertexArray);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, entries);
		for (int i = 0; i < 3; i++) {
			GL30C.glVertexAttribPointer(i, 4, GL11C.GL_FLOAT, false, RainColumns.BYTES, 16L * i);
		}
		GL30C.glVertexAttribPointer(3, 4, GL11C.GL_UNSIGNED_BYTE, true, RainColumns.BYTES, 48);
		GL30C.glVertexAttribIPointer(4, 2, GL11C.GL_SHORT, RainColumns.BYTES, 52);
		for (int i = 0; i < 5; i++) {
			GL30C.glEnableVertexAttribArray(i);
			oncePerEntry(i);
		}
	}

	static Program program() {
		return Program.draw("rain");
	}

	/** Only if there are {@link GpuFeatures#INSTANCES}. */
	static void oncePerEntry(int attribute) {
		if (GL.getCapabilities().OpenGL33) {
			GL33C.glVertexAttribDivisor(attribute, 1);
		} else {
			ARBInstancedArrays.glVertexAttribDivisorARB(attribute, 1);
		}
	}

	/** Something new is in a texture. */
	public static void uploaded(int texture) {
		if (rain != null) {
			rain.pictures.remove(texture);
		}
	}

	private static boolean isOurs() {
		var shader = RenderSystem.getShader();
		return on && GpuFeatures.INSTANCES && Settings.get().renderer && !Shading.isOn() && !ReplacedShaders.rain() && shader != null
				&& shader == GameRenderer.getParticleShader() && RenderSystem.getShaderColor()[3] <= 1;
	}

	private static Matrix4f view() {
		return RenderSystem.getProjectionMatrix().mul(RenderSystem.getModelViewMatrix(), VIEW);
	}

	/**
	 * Minecraft is about to go through the columns around the player.
	 * @return whether {@link #isInView} knows which ones it can leave out
	 */
	public static boolean begin() {
		if (!isOurs()) {
			return false;
		}
		RainColumns.look(view());
		return true;
	}

	/**
	 * @param reach how many blocks up and down Minecraft lets it rain.
	 * @return false if nobody can see the rain in this column of blocks
	 */
	public static boolean isInView(int x, int z, double cameraX, double cameraY, double cameraZ, int reach) {
		int middle = Mth.floor(cameraY);
		return RainColumns.isInView((float) (x + 0.5 - cameraX), (float) (z + 0.5 - cameraZ), (float) (middle - reach - cameraY),
				(float) (middle + reach - cameraY));
	}

	/** @return false if Minecraft has to do it */
	public static boolean draw(MeshData mesh) {
		var state = mesh.drawState();
		if (!isOurs() || state.format() != DefaultVertexFormat.PARTICLE || state.mode() != VertexFormat.Mode.QUADS) {
			return false;
		}
		if (rain == null) {
			rain = new Rain();
		}
		return rain.draw(MemoryUtil.memAddress(mesh.vertexBuffer()), state.vertexCount() / CURTAIN);
	}

	private boolean draw(long mesh, int curtains) {
		var streaks = pictures.computeIfAbsent(RenderSystem.getShaderTexture(0), Rain::look).orElse(null);
		if (streaks == null) {
			return false;
		}
		if (memoryBytes < RainColumns.most(curtains)) {
			memoryBytes = RainColumns.most(curtains);
			memory = MemoryUtil.nmemReallocChecked(memory, memoryBytes);
		}
		int count = RainColumns.read(mesh, curtains, view(), memory);
		if (count < 0) {
			return false;
		}
		if (count == 0 || streaks.count() == 0) {
			return true;
		}
		// Gives every texture the place that Minecraft's own shader would read it from
		var shader = RenderSystem.getShader();
		shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
				Minecraft.getInstance().getWindow());
		shader.apply();
		program.use();
		program.set("Sampler0", 0);
		program.set("Sampler2", 1);
		program.set("ModelViewMat", RenderSystem.getModelViewMatrix());
		program.set("ProjMat", RenderSystem.getProjectionMatrix());
		program.set("ColorModulator", RenderSystem.getShaderColor());
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		program.set("Streaks", streaks.streaks());
		TerrainRenderer.bindVertexArray(vertexArray);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, entries);
		GL15C.nglBufferData(GL15C.GL_ARRAY_BUFFER, (long) count * RainColumns.BYTES, memory, GL15C.GL_STREAM_DRAW);
		var order = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		order.bind(6 * streaks.count());
		GL31C.glDrawElementsInstanced(GL11C.GL_TRIANGLES, 6 * streaks.count(), order.type().asGLType, 0, count);
		shader.clear();
		TerrainRenderer.release();
		return true;
	}

	private static Optional<TextureStreaks> look(int texture) {
		RenderSystem.activeTexture(GL33C.GL_TEXTURE0);
		RenderSystem.bindTexture(texture);
		int width = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_WIDTH);
		int height = GlStateManager._getTexLevelParameter(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_HEIGHT);
		if (width <= 0 || height <= 0 || width * height > LARGEST || !is(GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST)
				|| !is(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST)
				|| !is(GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT) || !is(GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT)) {
			return Optional.empty();
		}
		try (var picture = new NativeImage(width, height, false)) {
			picture.downloadTexture(0, false);
			var visible = new boolean[width * height];
			for (int i = 0; i < visible.length; i++) {
				visible[i] = (picture.getPixelRGBA(i % width, i / width) >>> 24) >= VISIBLE;
			}
			return Optional.ofNullable(TextureStreaks.of(visible, width, height));
		}
	}

	private static boolean is(int parameter, int value) {
		return GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, parameter) == value;
	}
}
