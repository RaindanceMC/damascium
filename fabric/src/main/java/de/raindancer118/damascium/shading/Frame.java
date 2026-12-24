package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.shaders.RenderStage;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** The places where Minecraft hands over to the shader pack while it draws a picture. Without a pack nothing happens in here. */
public final class Frame {
	private interface Work {
		void run(Pipeline pipeline) throws IOException;
	}

	private static final int NOTHING = Integer.MIN_VALUE;

	private static Pipeline pipeline;
	/** While a block is drawn as an item */
	private static int blockEntityBefore = NOTHING;
	private static Camera camera;
	private static float partialTick;
	/** What the particle engine has to leave out, null for nothing */
	private static Boolean solidParticles;

	private Frame() {}

	/** Whether the world is being drawn with a pack right now */
	public static boolean isDrawing() {
		return pipeline != null;
	}

	/** A broken pack must not take the game with it, the rest of the picture is Minecraft's then. */
	private static void run(Work work) {
		try {
			work.run(pipeline);
		} catch (IOException | RuntimeException broken) {
			fail(broken);
		}
	}

	/** From here on everything is Minecraft's again, also in the middle of a picture. */
	private static void stop() {
		pipeline = null;
		solidParticles = null;
		blockEntityBefore = NOTHING;
		VertexMarks.forget();
	}

	private static void fail(Exception broken) {
		stop();
		Shading.fail(broken);
	}

	/** After Minecraft cleared the picture with the color of the fog */
	public static void begin(float partialTick, Camera camera, Matrix4f view, Matrix4f projection) {
		pipeline = Shading.pipeline();
		if (pipeline == null) {
			return;
		}
		Frame.camera = camera;
		Frame.partialTick = partialTick;
		run(pack -> {
			pack.begin(partialTick, view, projection, RenderSystem.getShaderFogColor());
			boolean isShadowFirst = pack.behind.isPossible();
			if (isShadowFirst) {
				drawShadow(pack);
			}
			if (pack.properties.flag("sky", true)) {
				pack.behind.begin(pack.terrain.early, view, projection, camera.getPosition());
				VertexMarks.stage(RenderStage.SKY);
				pack.horizon.draw(view, projection);
			}
			if (!isShadowFirst) {
				drawShadow(pack);
			}
			pack.prepare();
		});
	}

	private static void drawShadow(Pipeline pack) {
		if (pack.usesShadow) {
			pack.shadow.draw(camera, partialTick);
		}
	}

	/** The sky is done, and whatever other mods add to it. */
	public static void beforeTerrain() {
		if (pipeline != null) {
			pipeline.behind.end();
		}
	}

	/** 0 without a pack */
	public static float sunPathRotation() {
		return pipeline == null ? 0 : pipeline.directives.sunPathRotation;
	}

	public static void stage(RenderStage stage) {
		if (pipeline != null) {
			VertexMarks.stage(stage);
		}
	}

	public static void beforeTranslucent() {
		if (pipeline == null) {
			return;
		}
		run(pack -> {
			pack.beforeHand();
			HandPass.draw(true, partialTick, camera, pack.world.projection);
			pack.beforeTranslucent();
		});
	}

	public static void end() {
		if (pipeline == null) {
			return;
		}
		run(pack -> {
			HandPass.draw(false, partialTick, camera, pack.world.projection);
			pack.end();
			pack.twice.forget();
		});
		stop();
	}

	public static boolean skipsHand(ItemStack stack) {
		return HandPass.skips(stack);
	}

	/** Before the entities: particles without transparency, or all of them if the pack says so */
	public static void earlyParticles(LightTexture light) {
		if (pipeline == null || pipeline.particles.equals("after")) {
			return;
		}
		var before = VertexMarks.stage;
		VertexMarks.stage(RenderStage.PARTICLES);
		solidParticles = pipeline.particles.equals("mixed") ? true : null;
		Minecraft.getInstance().particleEngine.render(light, camera, partialTick);
		solidParticles = null;
		VertexMarks.stage(before);
	}

	/** @return whether anything is left for the usual place, behind the translucent terrain */
	public static boolean lateParticles() {
		if (pipeline == null) {
			return true;
		}
		solidParticles = pipeline.particles.equals("mixed") ? false : null;
		return !pipeline.particles.equals("before");
	}

	public static boolean draws(ParticleRenderType type) {
		return solidParticles == null
				|| solidParticles == (type == ParticleRenderType.PARTICLE_SHEET_OPAQUE || type == ParticleRenderType.PARTICLE_SHEET_LIT
						|| type == ParticleRenderType.CUSTOM || type == ParticleRenderType.NO_RENDER);
	}

	/** What is drawn from now on belongs to this entity. */
	public static void entity(Entity entity) {
		if (pipeline != null) {
			VertexMarks.entity(pipeline.names.entity(entity, camera.getEntity()));
		}
	}

	public static void blockEntity(BlockState state) {
		if (pipeline != null) {
			VertexMarks.blockEntity(pipeline.names.block(state));
		}
	}

	/** @return what {@link #restore} needs */
	public static int entity(String name) {
		int before = VertexMarks.entity;
		if (pipeline != null) {
			VertexMarks.entity(pipeline.names.entity(name));
		}
		return before;
	}

	public static void restore(int entity) {
		if (pipeline != null) {
			VertexMarks.entity(entity);
		}
	}

	public static void noEntity() {
		if (pipeline != null) {
			VertexMarks.entity(0);
			VertexMarks.blockEntity(0);
			VertexMarks.item(0);
		}
	}

	/** A block in a hand or on the ground counts as the block that it would be. */
	public static void item(ItemStack stack) {
		if (pipeline == null) {
			return;
		}
		if (stack.getItem() instanceof BlockItem item && !(item instanceof SolidBucketItem)) {
			blockEntityBefore = VertexMarks.blockEntity;
			VertexMarks.blockEntity(1);
			VertexMarks.item(Math.max(0, pipeline.names.block(item.getBlock().defaultBlockState())));
		} else {
			armor(stack);
		}
	}

	/** Armor that is worn is an item, whatever else it is. */
	public static void armor(ItemStack stack) {
		if (pipeline != null) {
			VertexMarks.item(pipeline.names.item(stack.getItem()));
		}
	}

	/** For what is worn and is no item, or not only */
	public static void wear(String name) {
		if (pipeline != null) {
			VertexMarks.item(pipeline.names.item(name));
		}
	}

	/** @return what {@link #noTrim} needs */
	public static int trim(ArmorTrim trim) {
		int before = VertexMarks.item;
		if (pipeline != null) {
			wear("minecraft:trim_" + trim.material().value().assetName());
		}
		return before;
	}

	public static void noTrim(int before) {
		if (pipeline != null) {
			VertexMarks.item(before);
		}
	}

	public static void noItem() {
		if (pipeline == null) {
			return;
		}
		VertexMarks.item(0);
		if (blockEntityBefore != NOTHING) {
			VertexMarks.blockEntity(blockEntityBefore);
			blockEntityBefore = NOTHING;
		}
	}

	public static void darkness(float strength) {
		WorldUniforms.darkness = strength;
	}

	/** Whether water or something else is right in front of the camera, no pack wants the glow of the sunset in there */
	public static boolean isInFluid() {
		return pipeline != null && camera.getFluidInCamera() != FogType.NONE;
	}

	/** Whether the pack does without something that is drawn over the picture */
	public static boolean hides(String overlay) {
		var pack = Shading.pipeline();
		return pack != null && !pack.properties.flag(overlay, true);
	}

	/** Whether rain and snow leave their depth behind, which Minecraft only does with its best graphics */
	public static boolean hasDeepRain() {
		return pipeline != null && pipeline.properties.flag("rain.depth", false);
	}

	/** Whether the pack wants no drops on the ground */
	public static boolean hidesDrops() {
		return pipeline != null && !pipeline.properties.weatherParticles();
	}

	/** How long the world is already being drawn, starts again every hour */
	static float seconds() {
		return pipeline.world.time;
	}

	/** Many packs paint the clouds themselves. */
	public static boolean hidesClouds() {
		return pipeline != null && "off".equals(pipeline.properties.clouds());
	}

	/** Whether the light looks at the world right now and not the player */
	public static boolean isShadow() {
		if (pipeline == null || !pipeline.terrain.isShadow) {
			return false;
		}
		// Whoever asks draws something else for the picture
		pipeline.twice.spoil();
		return true;
	}

	/** @return whether the entity is in the buffers now, because the light has just seen the very same */
	public static boolean repeat(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light) {
		return pipeline != null && (pose.last().pose().properties() & Matrix4fc.PROPERTY_IDENTITY) != 0
				&& pipeline.twice.repeat(entity, x, y, z, yaw, partialTick, light, buffers);
	}

	/** Whether the round shadows below entities are left out, because the pack throws real ones */
	public static boolean hasShadows() {
		return pipeline != null && pipeline.usesShadow;
	}

	/** Whether the sides of blocks are as bright as their light, for everything that Minecraft builds itself */
	public static boolean shadesItself() {
		return pipeline != null && pipeline.terrain.shadesItself();
	}

	/**
	 * A section of the terrain that Minecraft keeps, see {@link Sections}.
	 *
	 * @return whether Minecraft has nothing left to do
	 */
	public static boolean section(VertexBuffer buffer, RenderType type, float x, float y, float z, Matrix4f view, Matrix4f projection,
			ShaderInstance shader) {
		if (pipeline == null) {
			return false;
		}
		var world = pipeline.world;
		var before = VertexMarks.stage;
		VertexMarks.stage(Terrain.stage(type));
		world.isMarked = true;
		world.chunkOffset[0] = x;
		world.chunkOffset[1] = y;
		world.chunkOffset[2] = z;
		try {
			return draw(buffer, List.of(), view, projection, shader);
		} finally {
			world.isMarked = false;
			Arrays.fill(world.chunkOffset, 0);
			VertexMarks.stage(before);
		}
	}

	/** @return whether Minecraft has nothing left to do */
	public static boolean draw(VertexBuffer buffer, List<VertexMarks.Run> runs, Matrix4f view, Matrix4f projection, ShaderInstance shader) {
		if (pipeline == null) {
			return false;
		}
		pipeline.twice.spoil();
		try {
			return pipeline.draws.draw(buffer, runs, view, projection, shader);
		} catch (RuntimeException broken) {
			fail(broken);
			return false;
		}
	}
}
