package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.horizon.Horizon;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** The places where Minecraft hands over to the shader pack while it draws a picture. Without a pack nothing happens in here. */
public final class Frame {
	/** A part of the picture that may fail. */
	private interface Work {
		void run(Pipeline pipeline) throws IOException;
	}

	private record Fog(float start, float end, FogShape shape) {
		static Fog now() {
			return new Fog(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), RenderSystem.getShaderFogShape());
		}

		void set() {
			RenderSystem.setShaderFogStart(start);
			RenderSystem.setShaderFogEnd(end);
			RenderSystem.setShaderFogShape(shape);
		}
	}

	private static final int NOTHING = Integer.MIN_VALUE;

	/** What this picture is drawn with, null for Minecraft's own look and between two pictures. */
	private static Pipeline pipeline;
	/** What {@link VertexMarks} had before a block was drawn as an item, {@link #NOTHING} for the rest of the time. */
	private static int blockEntityBefore = NOTHING;
	private static Camera camera;
	private static float partialTick;
	/** Which half of the particles is being drawn, null for all of them. */
	private static Boolean solidParticles;
	/** What Minecraft wants for the terrain of this picture. Null if none was drawn. */
	private static Fog fogOfTerrain;

	private Frame() {}

	/** Whether the world is being drawn with a pack right now. */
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
		fogOfTerrain = null;
		blockEntityBefore = NOTHING;
		VertexMarks.forget();
	}

	/** The pack is given up. */
	public static void fail(Exception broken) {
		stop();
		Shading.fail(broken);
	}

	/** After Minecraft cleared the picture with the color of the fog. */
	public static void begin(float partialTick, Camera camera, Matrix4f view, Matrix4f projection) {
		pipeline = Shading.pipeline();
		if (pipeline == null) {
			return;
		}
		Frame.camera = camera;
		Frame.partialTick = partialTick;
		run(pack -> {
			pack.begin(partialTick, view, projection, RenderSystem.getShaderFogColor());
			boolean isShadowFirst = pack.skyBehindTerrain.isPossible();
			if (isShadowFirst) {
				drawShadow(pack);
			}
			if (pack.properties.flag("sky", true)) {
				pack.skyBehindTerrain.begin(pack.terrain.early, view, projection, camera.getPosition());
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
		if (pack.usesShadow && pack.world.keptShadow.isFresh()) {
			pack.shadow.draw(camera, partialTick);
		}
	}

	/** The sky is done, and whatever other mods add to it. */
	public static void beforeTerrain() {
		if (pipeline != null) {
			pipeline.skyBehindTerrain.end();
		}
	}

	/** By how many degrees the path of the sun is tilted, 0 without a pack. */
	public static float sunPathRotation() {
		return pipeline == null ? 0 : pipeline.directives.sunPathRotation;
	}

	/** Before a layer of the terrain nearby: draws what is behind it. */
	public static void beforeLayer(RenderType type) {
		boolean isOpaque = type == RenderType.solid();
		if (pipeline == null || pipeline.terrain.isShadow || !isOpaque && type != RenderType.translucent()) {
			return;
		}
		if (pipeline.world.distance.drawsHorizon()) {
			run(pack -> {
				DistantDraws.drawHorizon(pack.distant, isOpaque);
				if (!isOpaque) {
					pack.distant.afterWater();
				}
			});
		} else if (isOpaque) {
			fogOfTerrain = Fog.now();
		}
	}

	/** What is drawn from now on belongs to this part of the picture. */
	public static void stage(RenderStage stage) {
		if (pipeline != null) {
			VertexMarks.stage(stage);
		}
	}

	/** Everything solid is done but the hand. */
	public static void beforeTranslucent() {
		if (pipeline == null) {
			return;
		}
		run(pack -> {
			pack.distant.beforeHand();
			pack.beforeHand();
			HandPass.draw(true, partialTick, camera, pack.world.projection);
			pack.beforeTranslucent();
		});
	}

	/** The world is done. */
	public static void end() {
		if (pipeline == null) {
			return;
		}
		run(pack -> {
			pack.distant.lookAtRing();
			HandPass.draw(false, partialTick, camera, pack.world.projection);
			pack.end();
			pack.replay.forget();
			drawHorizon(pack.world);
		});
		stop();
	}

	/** Behind everything that the pack has drawn, if it leaves that out. */
	private static void drawHorizon(WorldUniforms world) {
		if (Horizon.current() == null || world.distance.drawsHorizon() || fogOfTerrain == null) {
			return;
		}
		var before = Fog.now();
		fogOfTerrain.set();
		Horizon.current().draw(world.view, world.projection, world.camera());
		before.set();
	}

	/** There is no world any more, for now. */
	public static void worldLeft() {
		Shading.worldLeft();
	}

	/** Some block became another one. */
	public static void blockChanged(BlockPos pos) {
		VoxelVolume.changed(pos);
	}

	/** The server has sent a chunk, maybe one that is there already. */
	public static void chunkArrived(ChunkPos pos) {
		VoxelVolume.arrived(pos);
	}

	/** Whether an item in the hand belongs to the other half than the one that is being drawn. */
	public static boolean skipsHand(ItemStack stack) {
		return HandPass.skips(stack);
	}

	/** Before the entities: particles without transparency, or all of them if the pack says so. */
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

	/** Whether particles of this type are drawn now. */
	public static boolean draws(ParticleRenderType type) {
		return solidParticles == null
				|| solidParticles == (type == ParticleRenderType.PARTICLE_SHEET_OPAQUE || type == ParticleRenderType.PARTICLE_SHEET_LIT
						|| type == ParticleRenderType.CUSTOM || type == ParticleRenderType.NO_RENDER);
	}

	/** What is drawn from now on belongs to this entity. */
	public static void entity(Entity entity) {
		if (pipeline != null) {
			VertexMarks.entity(pipeline.packIds.entity(entity, camera.getEntity()));
		}
	}

	/** Likewise for a block entity, which has the number of its block. */
	public static void blockEntity(BlockState state) {
		if (pipeline != null) {
			VertexMarks.blockEntity(pipeline.packIds.block(state));
		}
	}

	/**
	 * For what belongs to an entity but is something else for a pack, like its fire.
	 * @return what {@link #restore} needs
	 */
	public static int entity(String name) {
		int before = VertexMarks.entity;
		if (pipeline != null) {
			VertexMarks.entity(pipeline.packIds.entity(name));
		}
		return before;
	}

	/**
	 * For the name above an entity.
	 * @return what {@link #restore} needs
	 */
	public static int nameTag() {
		int owner = VertexMarks.entity;
		if (pipeline != null) {
			VertexMarks.entity(pipeline.packIds.nameTag(owner));
		}
		return owner;
	}

	public static void restore(int entity) {
		if (pipeline != null) {
			VertexMarks.entity(entity);
		}
	}

	/** What is drawn from now on belongs to nothing special. */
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
			VertexMarks.item(Math.max(0, pipeline.packIds.block(item.getBlock().defaultBlockState())));
		} else {
			armor(stack);
		}
	}

	/** Armor that is worn is an item, whatever else it is. */
	public static void armor(ItemStack stack) {
		if (pipeline != null) {
			VertexMarks.item(pipeline.packIds.item(stack.getItem()));
		}
	}

	/** For what is worn and is no item, or not only. */
	public static void wear(String name) {
		if (pipeline != null) {
			VertexMarks.item(pipeline.packIds.item(name));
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

	/** @param before what {@link #trim} returned */
	public static void noTrim(int before) {
		if (pipeline != null) {
			VertexMarks.item(before);
		}
	}

	/** Behind {@link #item}. */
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

	/** @param strength of the effect in the deep dark right now, 0 to 1 */
	public static void darkness(float strength) {
		WorldUniforms.darkness = strength;
	}

	/** Whether water or something else is right in front of the camera, no pack wants the glow of the sunset in there. */
	public static boolean isInFluid() {
		return pipeline != null && camera.getFluidInCamera() != FogType.NONE;
	}

	/** Whether the pack does without something that is drawn over the picture. */
	public static boolean hides(String overlay) {
		var pack = Shading.pipeline();
		return pack != null && !pack.properties.flag(overlay, true);
	}

	/** Whether the beams of beacons leave all of their depth behind, see {@link DeepBeam}. */
	static boolean hasDeepBeams() {
		return pipeline != null && pipeline.properties.flag("beacon.beam.depth", false);
	}

	/** Whether rain and snow leave their depth behind, which Minecraft only does with its best graphics. */
	public static boolean hasDeepRain() {
		return pipeline != null && pipeline.properties.flag("rain.depth", false);
	}

	/** Whether the pack wants no drops on the ground. They fall between two pictures. */
	public static boolean hidesDrops() {
		var pack = Shading.pipeline();
		return pack != null && !pack.properties.weatherParticles();
	}

	/** How long the world is already being drawn, starts again every hour. */
	static float seconds() {
		return pipeline.world.time;
	}

	/** Many packs paint the clouds themselves. */
	public static boolean hidesClouds() {
		return pipeline != null && "off".equals(pipeline.properties.clouds());
	}

	/** Whether the light looks at the world right now and not the player. What is drawn while somebody asks is not repeated. */
	public static boolean isShadow() {
		if (pipeline == null || !pipeline.terrain.isShadow) {
			return false;
		}
		// Whoever asks draws something else for the picture
		pipeline.replay.spoil();
		return true;
	}

	/** @return whether the entity is in the buffers now, because the light has just seen the very same */
	public static boolean repeat(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light) {
		return pipeline != null && (pose.last().pose().properties() & Matrix4fc.PROPERTY_IDENTITY) != 0
				&& pipeline.replay.repeat(entity, x, y, z, yaw, partialTick, light, buffers);
	}

	/** Whether the round shadows below entities are left out, because the pack throws real ones. */
	public static boolean hasShadows() {
		return pipeline != null && pipeline.usesShadow;
	}

	/** Whether the sides of blocks are as bright as their light, for everything that Minecraft builds itself. */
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
		var draw = pipeline.world.draw;
		var before = VertexMarks.stage;
		VertexMarks.stage(Sections.stage(type));
		draw.isMarked = true;
		draw.chunkOffset[0] = x;
		draw.chunkOffset[1] = y;
		draw.chunkOffset[2] = z;
		try {
			return draw(buffer, List.of(), view, projection, shader);
		} finally {
			draw.isMarked = false;
			Arrays.fill(draw.chunkOffset, 0);
			VertexMarks.stage(before);
		}
	}

	/** @return whether Minecraft has nothing left to do */
	public static boolean draw(VertexBuffer buffer, List<VertexMarks.Run> runs, Matrix4f view, Matrix4f projection, ShaderInstance shader) {
		if (pipeline == null) {
			return false;
		}
		pipeline.replay.spoil();
		try {
			return pipeline.draws.draw(buffer, runs, view, projection, shader);
		} catch (RuntimeException broken) {
			fail(broken);
			return false;
		}
	}
}
