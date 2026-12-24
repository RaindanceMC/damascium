package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.Batching;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.RenderStage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the map of what the sun or the moon sees.
 *
 * <p>What is in it and in which order comes from Iris (ShadowRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Shadow {
	private final Pipeline pipeline;
	private final EntityReplay replay;
	// What the pack wants to have on the map
	private final boolean hasTerrain;
	private final boolean hasTranslucent;
	private final boolean hasEntities;
	/** Without {@link #hasEntities} at least the player, with whatever he rides on. */
	private final boolean hasPlayer;
	private final boolean hasBlockEntities;
	/** Without {@link #hasBlockEntities} at least those that shine, for packs with colored light. */
	private final boolean hasLights;

	Shadow(Pipeline pipeline) {
		this.pipeline = pipeline;
		replay = pipeline.replay;
		var properties = pipeline.properties;
		hasTerrain = properties.flag("shadowTerrain", true);
		hasTranslucent = properties.flag("shadowTranslucent", true);
		hasEntities = properties.flag("shadowEntities", true);
		hasPlayer = properties.flag("shadowPlayer", false);
		hasBlockEntities = properties.flag("shadowBlockEntities", true);
		hasLights = properties.flag("shadowLightBlockEntities", false);
	}

	/** @return how many blocks away the player still wants shadows, the largest number without a limit */
	static float reach() {
		int chunks = Settings.get().shadowDistance;
		return chunks == Preset.EVERYWHERE ? Float.MAX_VALUE : chunks * 16;
	}

	/**
	 * Small shadows are lost in the distance anyway, so packs can give entities a shorter one than the terrain.
	 *
	 * @return the box around the camera that an entity has to touch, an endless one without a limit
	 */
	static AABB entityRange(Directives directives, Vec3 camera) {
		double reach = directives.shadowDistance * directives.shadowDistanceRenderMul * directives.entityShadowDistanceMul;
		// A negative distance of the terrain means that it has no limit
		boolean isEndless = reach < 0 || directives.entityShadowDistanceMul == 1;
		double size = isEndless ? Double.POSITIVE_INFINITY : 2 * reach;
		return AABB.ofSize(camera, size, size, size);
	}

	void draw(Camera camera, float partialTick) {
		var at = camera.getPosition();
		pipeline.beginShadow();
		pipeline.terrain.isShadow = true;
		var projection = RenderSystem.getProjectionMatrix();
		var sorting = RenderSystem.getVertexSorting();
		var view = RenderSystem.getModelViewStack();
		view.pushMatrix().set(pipeline.world.shadowView);
		RenderSystem.applyModelViewMatrix();
		RenderSystem.setProjectionMatrix(pipeline.world.shadowProjection, VertexSorting.ORTHOGRAPHIC_Z);
		pipeline.distant.beginShadow();
		try {
			drawMap(at, partialTick);
		} finally {
			pipeline.distant.endShadow();
			pipeline.terrain.isShadow = false;
			VertexMarks.stage(RenderStage.NONE);
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.setProjectionMatrix(projection, sorting);
		}
		pipeline.endShadow();
	}

	private void drawMap(Vec3 at, float partialTick) {
		boolean isLimited = reach() < Float.MAX_VALUE;
		boolean isOff = reach() == 0;
		if (hasTerrain && !isOff) {
			if (!isLimited) {
				pipeline.distant.drawShadow(false);
			}
			drawLayer(RenderType.solid(), at);
			drawLayer(RenderType.cutout(), at);
			drawLayer(RenderType.cutoutMipped(), at);
		}
		if (!isOff) {
			drawThings(at, partialTick);
		}
		pipeline.beforeTranslucentShadow();
		if (hasTranslucent && !isOff) {
			if (!isLimited) {
				pipeline.distant.drawShadow(true);
			}
			drawLayer(RenderType.translucent(), at);
		}
	}

	private void drawLayer(RenderType type, Vec3 at) {
		var world = pipeline.world;
		Minecraft.getInstance().levelRenderer.renderSectionLayer(type, at.x, at.y, at.z, world.shadowView, world.shadowProjection);
	}

	/** Draws entities and block entities. */
	private void drawThings(Vec3 at, float partialTick) {
		var game = Minecraft.getInstance();
		var buffers = game.renderBuffers().bufferSource();
		var batching = Batching.of(buffers);
		// What is not on the map cannot throw a shadow either
		var map = frustum(pipeline.world.shadowView, pipeline.world.shadowProjection, at);
		game.getEntityRenderDispatcher().prepare(game.level, game.gameRenderer.getMainCamera(), game.crosshairPickEntity);
		game.getBlockEntityRenderDispatcher().prepare(game.level, game.gameRenderer.getMainCamera(), game.hitResult);
		VertexMarks.stage(RenderStage.ENTITIES);
		batching.damascium$begin();
		drawEntities(map, at, buffers, batching);
		batching.damascium$end();
		buffers.endBatch();
		if (hasBlockEntities || hasLights) {
			VertexMarks.stage(RenderStage.BLOCK_ENTITIES);
			batching.damascium$begin();
			drawBlockEntities(map, at, partialTick, buffers, batching);
			batching.damascium$end();
			buffers.endBatch();
		}
	}

	private static Frustum frustum(Matrix4f view, Matrix4f projection, Vec3 at) {
		var frustum = new Frustum(view, projection);
		frustum.prepare(at.x, at.y, at.z);
		return frustum;
	}

	private void drawEntities(Frustum map, Vec3 at, MultiBufferSource.BufferSource buffers, Batching batching) {
		var game = Minecraft.getInstance();
		// What nobody sees is not worth a copy. Whoever does not collect finishes a buffer for each type, then there is nothing to copy
		Frustum picture = null;
		if (EntityReplay.on && batching.damascium$collects()) {
			picture = frustum(pipeline.world.view, pipeline.world.projection, at);
			replay.begin(buffers);
		}
		if (hasEntities) {
			double farthest = (double) reach() * reach();
			var range = entityRange(pipeline.directives, at);
			for (var entity : game.level.entitiesForRendering()) {
				if (!entity.isSpectator() && entity.distanceToSqr(at) < farthest
						&& (entity.noCulling || range.intersects(entity.getBoundingBoxForCulling().inflate(0.5)))
						&& game.getEntityRenderDispatcher().shouldRender(entity, map, at.x, at.y, at.z)) {
					draw(entity, at, buffers, batching, picture);
				}
			}
		} else if (hasPlayer && !game.player.isSpectator()) {
			draw(game.player, at, buffers, batching, picture);
			for (var passenger : game.player.getPassengers()) {
				draw(passenger, at, buffers, batching, picture);
			}
			if (game.player.getVehicle() != null) {
				draw(game.player.getVehicle(), at, buffers, batching, picture);
			}
		}
	}

	/** @param picture what the camera sees of the world, null if nothing is repeated */
	private void draw(Entity entity, Vec3 at, MultiBufferSource buffers, Batching batching, Frustum picture) {
		var game = Minecraft.getInstance();
		float partialTick = game.getTimer().getGameTimeDeltaPartialTick(!game.level.tickRateManager().isEntityFrozen(entity));
		if (entity.tickCount == 0) {
			entity.xOld = entity.getX();
			entity.yOld = entity.getY();
			entity.zOld = entity.getZ();
		}
		batching.damascium$next();
		var dispatcher = game.getEntityRenderDispatcher();
		double x = Mth.lerp((double) partialTick, entity.xOld, entity.getX()) - at.x;
		double y = Mth.lerp((double) partialTick, entity.yOld, entity.getY()) - at.y;
		double z = Mth.lerp((double) partialTick, entity.zOld, entity.getZ()) - at.z;
		float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
		int light = dispatcher.getPackedLightCoords(entity, partialTick);
		boolean isRecorded = picture != null && (entity.noCulling || picture.isVisible(entity.getBoundingBoxForCulling().inflate(0.5)))
				&& replay.knows(dispatcher.getRenderer(entity));
		dispatcher.render(entity, x, y, z, yaw, partialTick, new PoseStack(),
				isRecorded ? replay.record(entity, x, y, z, yaw, partialTick, light) : buffers, light);
		if (isRecorded) {
			replay.finish();
		}
	}

	private void drawBlockEntities(Frustum map, Vec3 at, float partialTick, MultiBufferSource buffers, Batching batching) {
		var game = Minecraft.getInstance();
		var dispatcher = game.getBlockEntityRenderDispatcher();
		int reach = Math.min(Math.min(game.options.getEffectiveRenderDistance(), Settings.get().shadowDistance),
				Mth.ceil(pipeline.directives.shadowDistance / 16));
		int middleX = SectionPos.blockToSectionCoord(at.x);
		int middleZ = SectionPos.blockToSectionCoord(at.z);
		var pose = new PoseStack();
		for (int x = middleX - reach; x <= middleX + reach; x++) {
			for (int z = middleZ - reach; z <= middleZ + reach; z++) {
				for (var blockEntity : game.level.getChunk(x, z).getBlockEntities().values()) {
					var renderer = dispatcher.getRenderer(blockEntity);
					var pos = blockEntity.getBlockPos();
					if (renderer != null && (hasBlockEntities || blockEntity.getBlockState().getLightEmission() > 0)
							&& map.isVisible(new AABB(pos).inflate(1)) && renderer.shouldRender(blockEntity, at)) {
						batching.damascium$next();
						pose.pushPose();
						pose.translate(pos.getX() - at.x, pos.getY() - at.y, pos.getZ() - at.z);
						dispatcher.render(blockEntity, partialTick, pose, buffers);
						pose.popPose();
					}
				}
			}
		}
	}
}
