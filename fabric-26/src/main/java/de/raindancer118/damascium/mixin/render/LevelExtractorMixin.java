package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells the engine what changes and where the camera is. */
@Mixin(value = LevelExtractor.class, priority = 1100)
abstract class LevelExtractorMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private LevelRenderer levelRenderer;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	private ClientLevel level;

	@Shadow
	public abstract void allChanged();

	/** Minecraft closes its own later, with the next frame of a world. The engine would keep the old world in memory until then. */
	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$leave(ClientLevel next, CallbackInfo ci) {
		Engine.end();
		Engine.nextWorld();
	}

	/** Our engine notes itself what changed. Minecraft would have an object for every section in reach, 1.6 million with 128 chunks. */
	@ModifyArg(
			method = "allChanged",
			index = 1,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/SectionUpdateTracker;<init>(Lnet/minecraft/world/level/LevelHeightAccessor;I)V"))
	private int damascium$tracksNothing(int distance) {
		return Engine.isMissing() ? distance : 0;
	}

	/** The player changed the settings, or the graphics card does not take a shader. */
	@Inject(method = "extract", at = @At("HEAD"))
	private void damascium$change(DeltaTracker delta, Camera camera, float partialTicks, CallbackInfo ci) {
		if (Engine.isOutdated()) {
			allChanged();
		}
	}

	@Inject(
			method = "extract",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=entities"))
	private void damascium$update(DeltaTracker delta, Camera camera, float partialTicks, CallbackInfo ci) {
		var engine = Engine.current();
		if (engine != null) {
			var state = levelRenderState.cameraRenderState;
			// What is drawn far away ends where a section begins, so that one has to be there at once
			long fade = Horizon.isInPlaceOfChunks() || Preview.isDrawing() ? 0 : Version.fade(minecraft.options);
			engine.configure(fade, Version.drawsFarFirst(minecraft.gameRenderer));
			engine.prioritize(minecraft.options.prioritizeChunkUpdates().get());
			engine.update(camera.position(), camera.getCullFrustum(), state.smartCull);
		}
	}

	/**
	 * Minecraft's own loop over the visible sections has nothing to iterate over, so this one runs before it. NeoForge has two methods of
	 * that name up to 26.2, and only calls the second one.
	 */
	@Inject(method = "extractVisibleBlockEntities*", at = @At("HEAD"))
	private void damascium$blockEntities(CallbackInfo ci, @Local(argsOnly = true) Camera camera, @Local(argsOnly = true) float partialTicks,
			@Local(argsOnly = true) LevelRenderState into) {
		if (Engine.current() == null) {
			return;
		}
		var at = camera.position();
		var dispatcher = levelRenderer.blockEntityRenderDispatcher();
		Engine.current().blockEntities(camera.getCullFrustum(), blockEntity -> {
			var state = dispatcher.tryExtractRenderState(blockEntity, partialTicks, damascium$cracks(blockEntity.getBlockPos(), at), false);
			if (state != null) {
				into.blockEntityRenderStates.add(state);
			}
		});
	}

	@Unique
	private ModelFeatureRenderer.CrumblingOverlay damascium$cracks(BlockPos pos, Vec3 camera) {
		var progress = level.destructionProgress().isEmpty() ? null : level.destructionProgress().get(pos.asLong());
		if (progress == null || progress.isEmpty()) {
			return null;
		}
		var pose = new PoseStack();
		pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		return new ModelFeatureRenderer.CrumblingOverlay(progress.last().getProgress(), pose.last());
	}

	@Inject(method = "applyFrustum", at = @At("HEAD"), cancellable = true)
	private void damascium$looks(Frustum frustum, CallbackInfo ci) {
		if (Engine.current() != null) {
			ci.cancel();
		}
	}

	@Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void damascium$changed(int x, int y, int z, boolean byPlayer, CallbackInfo ci) {
		if (Engine.current() != null) {
			Engine.current().sectionChanged(x, y, z, byPlayer);
			ci.cancel();
		}
	}

	@Inject(method = "totalSections", at = @At("HEAD"), cancellable = true)
	private void damascium$total(CallbackInfoReturnable<Double> result) {
		if (Engine.current() != null) {
			result.setReturnValue((double) Engine.current().slots());
		}
	}

	@Inject(method = "countRenderedSections", at = @At("HEAD"), cancellable = true)
	private void damascium$count(CallbackInfoReturnable<Integer> result) {
		if (Engine.current() != null) {
			result.setReturnValue(Engine.current().drawnSections());
		}
	}
}
