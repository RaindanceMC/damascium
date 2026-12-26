package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;

/** The uniforms that may change from draw to draw. Whoever draws fills in what the draw is about. */
final class DrawUniforms {
	private static final Minecraft GAME = Minecraft.getInstance();
	/** GL_EXP2, which the core profile has no name for. */
	private static final int EXPONENTIAL_FOG = 0x0801;

	RenderStage stage = RenderStage.NONE;
	int entity;
	int blockEntity;
	int item;
	Matrix4f view = new Matrix4f();
	Matrix4f projection = new Matrix4f();
	final float[] chunkOffset = new float[3];
	/** Whether the vertices come from {@link Sections}. */
	boolean isMarked;
	private final Matrix3f normals = new Matrix3f();
	private final Matrix4f unprojection = new Matrix4f();

	/** Nothing of the world is known about what is drawn next, but its stage. */
	void reset(RenderStage stage) {
		this.stage = stage;
		entity = 0;
		blockEntity = 0;
		item = 0;
	}

	void addTo(UniformTable table) {
		table.integerPerDraw("renderStage", () -> stage.ordinal());
		table.integerPerDraw("entityId", () -> entity);
		table.integerPerDraw("blockEntityId", () -> blockEntity);
		table.integerPerDraw("currentRenderedItemId", () -> item);
		table.matrixPerDraw("iris_ModelViewMat", () -> view);
		table.matrixPerDraw("iris_ProjMat", () -> projection);
		table.matrixPerDraw("iris_ProjMatInverse", () -> projection.invert(unprojection));
		table.matrixPerDraw("iris_TextureMat", RenderSystem::getTextureMatrix);
		table.floatsPerDraw("iris_NormalMat", 9, to -> view.normal(normals).get(to));
		table.floatsPerDraw("iris_ColorModulator", 4, to -> System.arraycopy(RenderSystem.getShaderColor(), 0, to, 0, 4));
		table.floatsPerDraw("iris_ChunkOffset", 3, to -> System.arraycopy(chunkOffset, 0, to, 0, 3));
		table.integerPerDraw("iris_Marked", () -> isMarked ? 1 : 0);
		table.floatsPerDraw("iris_LineWidth", 1, to -> to[0] = RenderSystem.getShaderLineWidth());
		table.floatsPerDraw("iris_ScreenSize", 2, to -> {
			to[0] = GAME.getMainRenderTarget().width;
			to[1] = GAME.getMainRenderTarget().height;
		});
		addFog(table);
		table.intsPerDraw("atlasSize", 2, to -> AtlasSizes.size(RenderSystem.getShaderTexture(0), to));
		table.intsPerDraw("gtextureSize", 2, to -> AtlasSizes.anySize(RenderSystem.getShaderTexture(0), to));
		table.intsPerDraw("blendFunc", 4, Blending::current);
	}

	private static void addFog(UniformTable table) {
		for (String prefix : List.of("iris_Fog", "fog")) {
			table.floatsPerDraw(prefix + "Start", 1, to -> to[0] = RenderSystem.getShaderFogStart());
			table.floatsPerDraw(prefix + "End", 1, to -> to[0] = RenderSystem.getShaderFogEnd());
			table.floatsPerDraw(prefix + "Density", 1, to -> to[0] = Math.max(0, fogDensity()));
		}
		table.floatsPerDraw("iris_FogColor", 4, to -> System.arraycopy(RenderSystem.getShaderFogColor(), 0, to, 0, 4));
		table.floatsPerDraw("fogColor", 3, to -> System.arraycopy(RenderSystem.getShaderFogColor(), 0, to, 0, 3));
		table.integerPerDraw("fogMode", () -> fogDensity() < 0 ? GL11C.GL_LINEAR : EXPONENTIAL_FOG);
		table.integerPerDraw("fogShape", () -> RenderSystem.getShaderFogShape() == FogShape.CYLINDER ? 1 : 0);
	}

	/** The fog of old versions in water, negative anywhere else. */
	private static float fogDensity() {
		if (GAME.gameRenderer.getMainCamera().getFluidInCamera() != FogType.WATER) {
			return -1;
		}
		if (!(GAME.gameRenderer.getMainCamera().getEntity() instanceof LocalPlayer player)) {
			return 0.05F;
		}
		float vision = player.getWaterVision();
		return 0.05F - vision * vision * 0.03F
				+ (player.level().getBiome(player.blockPosition()).is(BiomeTags.HAS_CLOSER_WATER_FOG) ? 0.005F : 0);
	}
}
