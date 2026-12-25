package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.batch.Batching;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import de.raindancer118.damascium.engine.FramePacing;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.platform.Stages;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.TerrainPasses;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Set;
import java.util.SortedSet;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands the terrain over to the engine. Without one, because the graphics card is too old, everything stays vanilla. Other mods that wait
 * at the same places come first, because this one ends most of these methods.
 */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class LevelRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private ClientLevel level;
	@Shadow
	@Final
	private RenderBuffers renderBuffers;
	@Shadow
	@Final
	private BlockEntityRenderDispatcher blockEntityRenderDispatcher;
	@Shadow
	@Final
	private Set<BlockEntity> globalBlockEntities;
	@Shadow
	@Final
	private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;
	@Shadow
	private SectionRenderDispatcher sectionRenderDispatcher;
	@Shadow
	private ViewArea viewArea;
	@Shadow
	@Final
	private SectionOcclusionGraph sectionOcclusionGraph;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	private int lastViewDistance;
	@Shadow
	private boolean generateClouds;
	@Shadow
	private int ticks;
	@Unique
	private Engine damascium$engine;
	/** The world was opened before its shader pack was ready. There is no engine until then, and nothing is drawn. */
	@Unique
	private boolean damascium$isWaiting;
	/** How often blocks or their light changed. */
	@Unique
	private int damascium$changes;
	/**
	 * Sable keeps the sections of its ships beside Minecraft's and builds and draws them from inside of these methods. For it they run to
	 * their end, with nothing left to do for the world itself.
	 */
	@Unique
	private static final boolean damascium$GUESTS = Platform.isLoaded("sable");

	@Shadow
	public abstract void graphicsChanged();

	@Shadow
	public abstract void allChanged();

	@Unique
	private void damascium$close() {
		if (damascium$engine != null) {
			damascium$engine.close();
			damascium$engine = null;
			Engine.show(null);
		}
	}

	/** Minecraft may have drawn the terrain until now. Otherwise the block entities it saw last would stay forever. */
	@Unique
	private void damascium$clear() {
		if (viewArea != null) {
			viewArea.releaseAllBuffers();
			viewArea = null;
		}
		sectionRenderDispatcher.blockUntilClear();
		sectionOcclusionGraph.waitAndReset(null);
		visibleSections.clear();
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$leave(ClientLevel next, CallbackInfo ci) {
		damascium$close();
		Engine.nextWorld();
		if (next == null) {
			Engine.tidy();
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void damascium$end(CallbackInfo ci) {
		damascium$close();
		Engine.tidy();
	}

	/** Without a level Minecraft does nothing, but still gets to the end, where other mods wait to start over as well. */
	@ModifyExpressionValue(
			method = "allChanged",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;level:Lnet/minecraft/client/multiplayer/ClientLevel;",
					ordinal = 0))
	private ClientLevel damascium$reload(ClientLevel level) {
		damascium$close();
		boolean wasWaiting = damascium$isWaiting;
		damascium$isWaiting = false;
		if (level == null) {
			return null;
		}
		int distance = minecraft.options.getEffectiveRenderDistance();
		// Never twice in a row, in case the pack does not call again
		damascium$isWaiting = !wasWaiting && Engine.isTooEarly();
		if (!damascium$isWaiting) {
			damascium$engine = Engine.create(level, (LevelRenderer) (Object) this, distance);
		}
		Engine.tidy();
		if ((Object) this == minecraft.levelRenderer) {
			Engine.show(damascium$engine);
		}
		if (damascium$engine == null && !damascium$isWaiting) {
			return level;
		}
		damascium$replaceMinecrafts(level, distance);
		return null;
	}

	/** What {@code allChanged} does besides creating sections. Whoever asks Minecraft about its own ones finds none. */
	@Unique
	private void damascium$replaceMinecrafts(ClientLevel level, int distance) {
		graphicsChanged();
		level.clearTintCaches();
		if (sectionRenderDispatcher == null) {
			// Has nothing to do, but the profiler and other mods ask it for numbers
			sectionRenderDispatcher = new SectionRenderDispatcher(level, (LevelRenderer) (Object) this, Util.backgroundExecutor(),
					renderBuffers, minecraft.getBlockRenderer(), minecraft.getBlockEntityRenderDispatcher());
		} else {
			sectionRenderDispatcher.setLevel(level);
		}
		damascium$clear();
		if (damascium$GUESTS || damascium$isWaiting) {
			// A single column, only there to be told about changes
			viewArea = new ViewArea(sectionRenderDispatcher, level, 0, (LevelRenderer) (Object) this);
		}
		if (damascium$isWaiting) {
			// Without an engine Minecraft itself hears about the chunks that arrive
			sectionOcclusionGraph.waitAndReset(viewArea);
		}
		generateClouds = true;
		ItemBlockRenderTypes.setFancy(Minecraft.useFancyGraphics());
		lastViewDistance = distance;
		synchronized (globalBlockEntities) {
			globalBlockEntities.clear();
		}
	}

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void damascium$look(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		if (damascium$engine != null) {
			damascium$engine.look(view, projection);
		}
		if (damascium$engine != null && TerrainPasses.current() == null && (Object) this == minecraft.levelRenderer) {
			float partialTick = delta.getGameTimeDeltaPartialTick(false);
			Mood.next(level, (double) ticks + partialTick, partialTick, camera.getPosition());
		} else {
			Mood.rest();
		}
	}

	/** A shader pack may leave out the sky behind the terrain, but only if it knows where that is. */
	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", remap = false))
	private void damascium$updateEarly(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci,
			@Local Frustum frustum) {
		if (damascium$engine != null && !damascium$isOutdated() && damascium$engine.wantsEarly()) {
			damascium$engine.updateEarly(camera.getPosition(), frustum, damascium$prepareUpdate(camera, minecraft.player.isSpectator()));
		}
	}

	@Unique
	private boolean damascium$isOutdated() {
		return minecraft.options.getEffectiveRenderDistance() != lastViewDistance || !damascium$engine.keepsUp();
	}

	/** @return whether walls hide what is behind them */
	@Unique
	private boolean damascium$prepareUpdate(Camera camera, boolean spectator) {
		Entity.setViewScale(Mth.clamp(minecraft.options.getEffectiveRenderDistance() / 8.0, 1.0, 2.5)
				* minecraft.options.entityDistanceScaling().get());
		damascium$engine.prioritize(minecraft.options.prioritizeChunkUpdates().get());
		var pos = camera.getBlockPosition();
		return minecraft.smartCull && !(spectator && level.getBlockState(pos).isSolidRender(level, pos));
	}

	/**
	 * Does not end the method, because Fabric API tells other mods at its end that the terrain can be drawn. What is left of it does
	 * nothing.
	 */
	@Inject(method = "setupRender", at = @At("HEAD"))
	private void damascium$update(Camera camera, Frustum frustum, boolean captured, boolean spectator, CallbackInfo ci) {
		if (damascium$isWaiting || (damascium$engine == null ? Engine.isMissing() : damascium$isOutdated())) {
			allChanged();
		}
		if (damascium$engine != null) {
			damascium$engine.update(camera.getPosition(), frustum, damascium$prepareUpdate(camera, spectator));
			var horizon = damascium$horizon();
			if (horizon != null) {
				horizon.update(damascium$engine, camera.getPosition());
			}
		}
	}

	/** Only for the picture of the player, others may show another world. */
	@Unique
	private Horizon damascium$horizon() {
		return (Object) this == minecraft.levelRenderer ? Horizon.current() : null;
	}

	@WrapWithCondition(
			method = "setupRender",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ViewArea;repositionCamera(DD)V"))
	private boolean damascium$hasArea(ViewArea area, double x, double z) {
		return damascium$engine == null;
	}

	/** With a captured frustum Minecraft does not search for visible sections. */
	@ModifyVariable(
			method = "setupRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;setCamera(Lnet/minecraft/world/phys/Vec3;)V"),
			argsOnly = true,
			ordinal = 0)
	private boolean damascium$searches(boolean captured) {
		return captured || damascium$engine != null;
	}

	@Inject(method = "compileSections", at = @At("HEAD"), cancellable = true)
	private void damascium$compile(Camera camera, CallbackInfo ci) {
		if (damascium$engine != null && !damascium$GUESTS) {
			ci.cancel();
		}
	}

	/** Minecraft would go on searching from there, but only the engine searches. Sable's sections get here when they are done. */
	@Inject(method = "addRecentlyCompiledSection", at = @At("HEAD"), cancellable = true)
	private void damascium$compiled(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
		if (damascium$engine != null) {
			ci.cancel();
		}
	}

	@Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true)
	private void damascium$draw(RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		FramePacing.mark();
		if (damascium$engine != null) {
			Frame.beforeLayer(type);
			damascium$engine.draw(type, view, projection, x, y, z);
			var horizon = TerrainPasses.current() == null ? damascium$horizon() : null;
			if (horizon != null && type == RenderType.cutout()) {
				horizon.draw(view, projection, new Vec3(x, y, z));
			} else if (horizon != null && type == RenderType.translucent()) {
				horizon.drawBorder(view, projection, new Vec3(x, y, z));
			}
			if (damascium$GUESTS) {
				return;
			}
			Stages.drawn(type, (LevelRenderer) (Object) this, view, projection, ticks, minecraft.gameRenderer.getMainCamera());
			// Minecraft does that even if there was nothing to draw. Distant Horizons draws right before, and leaves something else bound
			// than Minecraft believes
			BufferUploader.invalidate();
			ci.cancel();
		}
	}

	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void damascium$clouds(PoseStack pose, Matrix4f view, Matrix4f projection, float partialTick, double x, double y, double z,
			CallbackInfo ci) {
		float height = level.effects().getCloudHeight();
		if (damascium$engine == null || Float.isNaN(height) || TerrainPasses.current() != null) {
			return;
		}
		FogRenderer.levelFogColor();
		if (damascium$engine.drawClouds(new Matrix4f(pose.last().pose()).mul(view), projection, new Vec3(x, y, z), height,
				(double) ticks + partialTick, level.getCloudColor(partialTick), minecraft.options.getCloudsType())) {
			ci.cancel();
		}
	}

	/** Minecraft's own loop over the visible sections has nothing to iterate over, so this one runs before it. */
	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=blockentities",
					shift = At.Shift.AFTER))
	private void damascium$blockEntities(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci, @Local PoseStack pose, @Local MultiBufferSource.BufferSource buffers,
			@Local Frustum frustum) {
		if (damascium$engine == null) {
			return;
		}
		var at = camera.getPosition();
		float partialTick = delta.getGameTimeDeltaPartialTick(false);
		var renderer = (LevelRenderer) (Object) this;
		var batching = Batching.of(buffers);
		StaticBlockEntities.beginFrame(ticks, damascium$changes, minecraft.screen != null);
		boolean isUsual = destructionProgress.isEmpty() && !Batches.isPlain;
		damascium$engine.blockEntities(frustum, blockEntity -> {
			if (!Stages.shows(blockEntity, renderer, blockEntityRenderDispatcher, frustum)) {
				return;
			}
			batching.damascium$next();
			if (isUsual && StaticBlockEntities.repeatUnchanged(blockEntity, at, partialTick, batching)) {
				return;
			}
			var pos = blockEntity.getBlockPos();
			pose.pushPose();
			pose.translate(pos.getX() - at.x, pos.getY() - at.y, pos.getZ() - at.z);
			blockEntityRenderDispatcher.render(blockEntity, partialTick, pose, damascium$cracks(pos, pose, buffers));
			pose.popPose();
		});
	}

	@Unique
	private MultiBufferSource damascium$cracks(BlockPos pos, PoseStack pose, MultiBufferSource.BufferSource buffers) {
		var progress = destructionProgress.isEmpty() ? null : destructionProgress.get(pos.asLong());
		if (progress == null || progress.isEmpty() || progress.last().getProgress() < 0) {
			return buffers;
		}
		var cracks = new SheetedDecalTextureGenerator(
				renderBuffers.crumblingBufferSource().getBuffer(ModelBakery.DESTROY_TYPES.get(progress.last().getProgress())), pose.last(),
				1.0F);
		return type -> type.affectsCrumbling() ? VertexMultiConsumer.create(cracks, buffers.getBuffer(type)) : buffers.getBuffer(type);
	}

	@Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void damascium$changed(int x, int y, int z, boolean important, CallbackInfo ci) {
		damascium$changes++;
		if (damascium$engine != null) {
			damascium$engine.sectionChanged(x, y, z, important);
			if (damascium$GUESTS) {
				viewArea.setDirty(x, y, z, important);
			}
			ci.cancel();
		}
	}

	@Inject(method = "onChunkLoaded", at = @At("HEAD"), cancellable = true)
	private void damascium$chunkLoaded(ChunkPos pos, CallbackInfo ci) {
		if (damascium$engine != null) {
			damascium$engine.chunkLoaded(pos.x, pos.z);
			ci.cancel();
		}
	}

	@Inject(method = "isSectionCompiled", at = @At("HEAD"), cancellable = true)
	private void damascium$isReady(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
		if (damascium$engine != null) {
			result.setReturnValue(damascium$engine.isReady(pos));
		}
	}

	@Inject(method = "hasRenderedAllSections", at = @At("HEAD"), cancellable = true)
	private void damascium$isIdle(CallbackInfoReturnable<Boolean> result) {
		if (damascium$engine != null) {
			result.setReturnValue(damascium$engine.isViewComplete());
		} else if (damascium$isWaiting) {
			result.setReturnValue(false);
		}
	}

	@Inject(method = "countRenderedSections", at = @At("HEAD"), cancellable = true)
	private void damascium$count(CallbackInfoReturnable<Integer> result) {
		if (damascium$engine != null) {
			result.setReturnValue(damascium$engine.drawnSections());
		}
	}

	@Inject(method = "getTotalSections", at = @At("HEAD"), cancellable = true)
	private void damascium$total(CallbackInfoReturnable<Double> result) {
		if (damascium$engine != null) {
			result.setReturnValue((double) damascium$engine.slots());
		}
	}

	@Inject(method = "getSectionStatistics", at = @At("HEAD"), cancellable = true)
	private void damascium$statistics(CallbackInfoReturnable<String> result) {
		if (damascium$engine != null) {
			var horizon = damascium$horizon();
			result.setReturnValue(damascium$engine.statistics() + (horizon == null ? "" : ", " + horizon.statistics()));
		}
	}
}
