package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL44C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.engine.FarPack;
import de.raindancer118.damascium.engine.PackTerrain;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.shaders.RenderStage;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The places where Minecraft hands over to the shader pack while it draws a picture. Without a pack nothing happens in here. */
public final class Frame {
	/** A part of the picture that may fail. */
	private interface Work {
		void run(Pipeline pipeline) throws IOException;
	}

	private static final int NOTHING = Integer.MIN_VALUE;

	/** What this picture is drawn with, null for Minecraft's own look and between two pictures. */
	private static Pipeline pipeline;
	/** What {@link VertexMarks} had before a block was drawn as an item, {@link #NOTHING} for the rest of the time. */
	private static int blockEntityBefore = NOTHING;
	private static Camera camera;
	private static float partialTick;
	private static FogData fog;
	private static Vector4f fogColor;
	/** Whether the light looks at the world right now and not the player. */
	private static boolean isShadow;
	/** Whether the pack has begun with the picture. */
	private static boolean isPainting;
	/** Whether there is something to give back. */
	private static boolean isOpen;

	private Frame() {}

	/** Whether the world is being drawn with a pack right now, or put together for that. */
	public static boolean isDrawing() {
		return pipeline != null;
	}

	/** Whether what Minecraft draws now may be a part of the picture that the pack makes. */
	static boolean isPainting() {
		return isPainting;
	}

	/** A broken pack must not take the game with it, the rest of the picture is Minecraft's then. */
	private static void run(Work work) {
		ClassicDepth.on();
		try {
			work.run(pipeline);
		} catch (IOException | RuntimeException broken) {
			fail(broken);
		}
	}

	/** From here on everything is Minecraft's again, also in the middle of a picture. */
	private static void stop() {
		if (isPainting) {
			GameState.restoreBlending();
		}
		pipeline = null;
		isPainting = false;
		isShadow = false;
		ClassicDepth.off();
		blockEntityBefore = NOTHING;
		PackTerrain.end();
		VertexMarks.forget();
	}

	/** Gives back what the picture has used up. No render pass may be open, so not where it breaks. */
	private static void giveBack() {
		if (isOpen) {
			isOpen = false;
			Features.endFrame();
			PackTerrain.endFrame();
			FarPack.endFrame();
		}
	}

	/** The pack is given up. A render pass may be open. */
	public static void fail(Exception broken) {
		if (isPainting) {
			// Minecraft's own depth counts from the other side, and it may be in the middle of a render pass
			glClearTexImage(GameState.id(depth()), 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[] {0});
		}
		stop();
		Shading.fail(broken);
	}

	private static GpuTexture depth() {
		return Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture();
	}

	/** Before Minecraft puts together what is in the world, so that all of it knows what it belongs to. */
	public static void open(Camera camera) {
		// Another one may have ended in the middle
		stop();
		giveBack();
		isOpen = true;
		pipeline = Shading.pipeline();
		Frame.camera = camera;
	}

	/**
	 * After Minecraft cleared the picture with the color of the fog.
	 * @param projection the way Minecraft counts depth
	 */
	public static void begin(float partialTick, Matrix4f view, Matrix4f projection, FogData fog, Vector4f fogColor) {
		if (pipeline == null) {
			return;
		}
		VertexMarks.forget();
		isPainting = true;
		RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(depth(), 1);
		Frame.partialTick = partialTick;
		Frame.fog = fog;
		Frame.fogColor = fogColor;
		setFog(false);
		GameState.forgetTextures();
		run(pack -> {
			var classic = ClassicDepth.classic(projection);
			pack.begin(partialTick, view, classic, GameState.getShaderFogColor());
			PackTerrain.begin(view, projection, classic, camera.position());
			boolean isShadowFirst = pack.skyBehindTerrain.isPossible();
			if (isShadowFirst) {
				drawShadow(pack);
			}
			if (pack.properties.flag("sky", true)) {
				pack.skyBehindTerrain.begin(pack.terrain.early, view, classic, camera.position());
				VertexMarks.stage(RenderStage.SKY);
				pack.horizon.draw();
			}
			if (!isShadowFirst) {
				drawShadow(pack);
			}
			pack.prepare();
		});
	}

	/** Whatever is closer hides more: the fog in water and in caves, or that at the end of the view. */
	private static void setFog(boolean isSky) {
		boolean isThick = fog.environmentalEnd < fog.renderDistanceEnd;
		if (!isSky && !isThick && Horizon.isInFogOfPack()) {
			// It expects no other one. Minecraft's would end with the chunks and hide what is behind them
			GameState.setFog(Details.NO_FOG, 2 * Details.NO_FOG, fogColor.x, fogColor.y, fogColor.z, fogColor.w);
			return;
		}
		float start = isSky ? 0 : isThick ? fog.environmentalStart : fog.renderDistanceStart;
		float end = isSky ? fog.skyEnd : isThick ? fog.environmentalEnd : fog.renderDistanceEnd;
		GameState.setFog(start, end, fogColor.x, fogColor.y, fogColor.z, fogColor.w);
	}

	private static void drawShadow(Pipeline pack) {
		if (pack.usesShadow && pack.world.keptShadow.isFresh()) {
			isShadow = true;
			try {
				pack.shadow.draw(camera, partialTick);
			} finally {
				isShadow = false;
			}
		}
	}

	/** Before the terrain nearby. */
	public static void beforeTerrain() {
		if (pipeline != null) {
			VertexMarks.stage(RenderStage.NONE);
			setFog(false);
			pipeline.skyBehindTerrain.end();
			drawHorizon(true);
		}
	}

	private static void drawHorizon(boolean isOpaque) {
		boolean isOwn = pipeline.world.distance.drawsHorizon();
		if (isOwn || Distance.isDrawn()) {
			run(pack -> {
				if (isOwn) {
					DistantDraws.drawHorizon(pack.distant, isOpaque);
				} else {
					DistantHorizons.draw(isOpaque);
				}
				if (!isOpaque) {
					pack.distant.afterWater();
				}
			});
		}
	}

	/** By how many degrees the path of the sun is tilted, 0 without a pack. */
	public static float sunPathRotation() {
		return pipeline == null ? 0 : pipeline.directives.sunPathRotation;
	}

	/** What is drawn from now on belongs to this part of the picture. */
	public static void stage(RenderStage stage) {
		if (pipeline != null) {
			if (stage == RenderStage.SKY) {
				setFog(true);
			}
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
		if (pipeline != null) {
			drawHorizon(false);
		}
	}

	/** The world is done. */
	public static void end() {
		if (pipeline == null) {
			giveBack();
			return;
		}
		run(pack -> {
			pack.distant.lookAtRing();
			HandPass.draw(false, partialTick, camera, pack.world.projection);
			pack.end();
			if (PackTerrain.current() != null && !pack.world.distance.drawsHorizon()) {
				PackTerrain.current().drawBeyond();
			}
		});
		stop();
		giveBack();
	}

	/** There is no world any more, for now. */
	public static void worldLeft() {
		Shading.worldLeft();
		PackTerrain.forget();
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

	/**
	 * Which particles are drawn now: a pack may want all of them before the deferred programs, or behind.
	 *
	 * @param isTranslucent the half that is asked for
	 * @param isLate whether the deferred programs are done
	 */
	public static boolean drawsParticles(boolean isTranslucent, boolean isLate) {
		return switch (pipeline.particles) {
			case "before" -> !isLate;
			case "after" -> isLate;
			default -> isTranslucent == isLate;
		};
	}

	/** The number of an entity, for the moment when it is drawn. */
	public static int idOf(Entity entity) {
		var pack = Shading.pipeline();
		return pack == null ? 0 : pack.packIds.entity(entity, Minecraft.getInstance().getCameraEntity());
	}

	/** What is drawn from now on belongs to this entity. */
	public static void entity(int id) {
		if (pipeline != null) {
			VertexMarks.entity(id);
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
			trim.material().unwrapKey().ifPresent(key -> wear("minecraft:trim_" + key.identifier().getPath()));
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
		return pipeline != null && camera.getFogType() != FogType.NONE;
	}

	/** Whether the pack does without something that is drawn over the picture. */
	public static boolean hides(String overlay) {
		var pack = Shading.pipeline();
		return pack != null && !pack.properties.flag(overlay, true);
	}

	/** Whether the glow around the beams of beacons leaves its depth behind, see {@link GamePipeline#isBeam}. */
	static boolean hasDeepBeams() {
		return pipeline != null && pipeline.properties.flag("beacon.beam.depth", false);
	}

	/** Whether rain and snow leave their depth behind, which Minecraft only does with its best graphics. */
	public static boolean hasDeepRain() {
		return pipeline != null && pipeline.properties.flag("rain.depth", false);
	}

	/** Whether the pack wants no drops on the ground. */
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

	/** Whether the light looks at the world right now and not the player. */
	public static boolean isShadow() {
		return isShadow;
	}

	/** Whether the round shadows below entities are left out, because the pack throws real ones. */
	public static boolean hasShadows() {
		return pipeline != null && pipeline.usesShadow;
	}

	/** Whether the sides of blocks are as bright as their light, for everything that Minecraft builds itself. */
	public static boolean shadesItself() {
		return pipeline != null && pipeline.terrain.shadesItself();
	}

	/** @return whether Minecraft has nothing left to do */
	static boolean draw(GameMesh mesh, List<VertexMarks.Run> runs, GamePipeline shader) {
		try {
			return pipeline.draws.draw(mesh, runs, RenderSystem.getModelViewMatrixCopy(), pipeline.world.projection, shader);
		} catch (RuntimeException broken) {
			fail(broken);
			return false;
		}
	}
}
