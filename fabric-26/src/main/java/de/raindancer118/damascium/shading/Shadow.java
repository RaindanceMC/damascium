package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.PackTerrain;
import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.RenderStage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the map of what the sun or the moon sees.
 *
 * <p>What is in it and in which order comes from Iris (ShadowRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Shadow {
	private final Pipeline pipeline;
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
		var at = camera.position();
		pipeline.beginShadow();
		pipeline.terrain.isShadow = true;
		Features.setView(pipeline.world.shadowView, pipeline.world.shadowProjection, ProjectionType.ORTHOGRAPHIC);
		pipeline.distant.beginShadow();
		try {
			drawMap(at, partialTick);
		} finally {
			pipeline.distant.endShadow();
			pipeline.terrain.isShadow = false;
			VertexMarks.stage(RenderStage.NONE);
			Features.forget();
			Features.restoreView();
		}
		pipeline.endShadow();
	}

	private void drawMap(Vec3 at, float partialTick) {
		boolean isLimited = reach() < Float.MAX_VALUE;
		boolean isOff = reach() == 0;
		if (hasTerrain && !isOff) {
			drawTerrain(false, isLimited);
		}
		if (!isOff) {
			drawThings(at, partialTick);
		}
		pipeline.beforeTranslucentShadow();
		if (hasTranslucent && !isOff) {
			drawTerrain(true, isLimited);
		}
	}

	private void drawTerrain(boolean isTranslucent, boolean isLimited) {
		if (!isLimited) {
			pipeline.distant.drawShadow(isTranslucent);
		}
		var terrain = PackTerrain.current();
		if (terrain != null) {
			terrain.drawShadow(isTranslucent, pipeline.world.shadowView, pipeline.world.shadowProjection);
		}
	}

	/** Draws entities and block entities. */
	private void drawThings(Vec3 at, float partialTick) {
		// What is not on the map cannot throw a shadow either
		var map = new Frustum(pipeline.world.shadowView, pipeline.world.shadowProjection);
		map.prepare(at.x, at.y, at.z);
		VertexMarks.stage(RenderStage.ENTITIES);
		drawEntities(map, at, partialTick);
		if (hasBlockEntities || hasLights) {
			VertexMarks.stage(RenderStage.BLOCK_ENTITIES);
			drawBlockEntities(map, at, partialTick);
		}
		Features.draw();
	}

	private void drawEntities(Frustum map, Vec3 at, float partialTick) {
		var game = Minecraft.getInstance();
		var pose = new PoseStack();
		if (hasEntities) {
			double farthest = (double) reach() * reach();
			var range = entityRange(pipeline.directives, at);
			for (var entity : game.level.entitiesForRendering()) {
				if (!entity.isSpectator() && entity.distanceToSqr(at) < farthest && isIn(range, entity)
						&& game.getEntityRenderDispatcher().shouldRender(entity, map, at.x, at.y, at.z, partialTick)) {
					draw(entity, at, pose);
				}
			}
		} else if (hasPlayer && !game.player.isSpectator()) {
			draw(game.player, at, pose);
			for (var passenger : game.player.getPassengers()) {
				draw(passenger, at, pose);
			}
			if (game.player.getVehicle() != null) {
				draw(game.player.getVehicle(), at, pose);
			}
		}
	}

	private static boolean isIn(AABB range, Entity entity) {
		return range.getXsize() == Double.POSITIVE_INFINITY || range.intersects(entity.getBoundingBox().inflate(0.5));
	}

	private void draw(Entity entity, Vec3 at, PoseStack pose) {
		var game = Minecraft.getInstance();
		float partialTick = game.getDeltaTracker().getGameTimeDeltaPartialTick(!game.level.tickRateManager().isEntityFrozen(entity));
		if (entity.tickCount == 0) {
			entity.xOld = entity.getX();
			entity.yOld = entity.getY();
			entity.zOld = entity.getZ();
		}
		var state = game.getEntityRenderDispatcher().extractEntity(entity, partialTick);
		state.outlineColor = 0;
		state.nameTag = null;
		state.scoreText = null;
		state.shadowPieces.clear();
		game.getEntityRenderDispatcher().submit(state, Features.camera(), state.x - at.x, state.y - at.y, state.z - at.z, pose,
				Features.storage());
	}

	private void drawBlockEntities(Frustum map, Vec3 at, float partialTick) {
		var game = Minecraft.getInstance();
		int reach = Math.min(Math.min(game.options.getEffectiveRenderDistance(), Settings.get().shadowDistance),
				Mth.ceil(pipeline.directives.shadowDistance / 16));
		int middleX = SectionPos.blockToSectionCoord(at.x);
		int middleZ = SectionPos.blockToSectionCoord(at.z);
		var pose = new PoseStack();
		for (int x = middleX - reach; x <= middleX + reach; x++) {
			for (int z = middleZ - reach; z <= middleZ + reach; z++) {
				for (var blockEntity : game.level.getChunk(x, z).getBlockEntities().values()) {
					if ((hasBlockEntities || blockEntity.getBlockState().getLightEmission() > 0)
							&& map.isVisible(new AABB(blockEntity.getBlockPos()).inflate(1))) {
						draw(blockEntity, at, partialTick, pose);
					}
				}
			}
		}
	}

	private static <E extends BlockEntity> void draw(E blockEntity, Vec3 at, float partialTick, PoseStack pose) {
		var dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
		var renderer = dispatcher.getRenderer(blockEntity);
		// Minecraft asks for those that can be seen from far away apart from the others
		var state = renderer == null ? null
				: dispatcher.tryExtractRenderState(blockEntity, partialTick, null, renderer.shouldRenderOffScreen());
		if (state != null) {
			var pos = blockEntity.getBlockPos();
			pose.pushPose();
			pose.translate(pos.getX() - at.x, pos.getY() - at.y, pos.getZ() - at.z);
			dispatcher.submit(state, pose, Features.storage(), Features.camera());
			pose.popPose();
		}
	}
}
