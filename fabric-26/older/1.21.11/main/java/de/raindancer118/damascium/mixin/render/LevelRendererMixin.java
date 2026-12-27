package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.preview.Preview;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.LeavesBlock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands the terrain over to the engine. While there is one, Minecraft has no sections at all, as if the world was not there yet. */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class LevelRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private SectionOcclusionGraph sectionOcclusionGraph;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> nearbyVisibleSections;
	@Shadow
	@Final
	private CloudRenderer cloudRenderer;
	@Shadow
	@Final
	private WorldBorderRenderer worldBorderRenderer;
	@Shadow
	private ClientLevel level;
	@Shadow
	private ViewArea viewArea;
	@Shadow
	private SectionRenderDispatcher sectionRenderDispatcher;
	@Shadow
	private int lastViewDistance;
	@Unique
	private long damascium$cameraSection;

	@Shadow
	public abstract void allChanged();

	@Inject(method = {"setLevel", "close"}, at = @At("HEAD"))
	private void damascium$end(CallbackInfo ci) {
		Engine.end();
		Engine.nextWorld();
	}

	@Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
	private void damascium$begin(CallbackInfo ci) {
		if (level == null) {
			return;
		}
		if (Engine.isMissing()) {
			Engine.end();
			return;
		}
		Engine.handOver();
		damascium$clear();
		level.clearTintCaches();
		var options = minecraft.options;
		if (!Engine.begin(level, (section, read) -> {
		}, options)) {
			return;
		}
		cloudRenderer.markForRebuild();
		ItemBlockRenderTypes.setCutoutLeaves(options.cutoutLeaves().get());
		LeavesBlock.setCutoutLeaves(options.cutoutLeaves().get());
		lastViewDistance = options.getEffectiveRenderDistance();
		ci.cancel();
	}

	/** Minecraft may have drawn the terrain until now. */
	@Unique
	private void damascium$clear() {
		if (viewArea != null) {
			viewArea.releaseAllBuffers();
			viewArea = null;
		}
		if (sectionRenderDispatcher != null) {
			sectionRenderDispatcher.dispose();
			sectionRenderDispatcher = null;
		}
		sectionOcclusionGraph.waitAndReset(null);
		visibleSections.clear();
		nearbyVisibleSections.clear();
	}

	/** Minecraft would search its own sections in here. */
	@Inject(method = "cullTerrain", at = @At("HEAD"), cancellable = true)
	private void damascium$update(Camera camera, Frustum frustum, boolean spectator, CallbackInfo ci) {
		if (Engine.isOutdated()
				|| Engine.current() != null && minecraft.options.getEffectiveRenderDistance() != lastViewDistance) {
			allChanged();
		}
		var engine = Engine.current();
		if (engine == null) {
			return;
		}
		long section = SectionPos.asLong(BlockPos.containing(camera.position()));
		if (section != damascium$cameraSection) {
			damascium$cameraSection = section;
			worldBorderRenderer.invalidate();
		}
		boolean inside = spectator && level.getBlockState(camera.blockPosition()).isSolidRender();
		// What is drawn far away ends where a section begins, so that one has to be there at once
		long fade = Horizon.isInPlaceOfChunks() || Preview.isDrawing() ? 0 : Version.fade(minecraft.options);
		engine.configure(fade, Version.drawsFarFirst(minecraft.gameRenderer));
		engine.prioritize(minecraft.options.prioritizeChunkUpdates().get());
		engine.update(camera.position(), frustum, minecraft.smartCull && !inside);
		ci.cancel();
	}

	/** Without sections there is nothing to build and nobody to tell. */
	@Inject(method = {"compileSections", "onSectionBecomingNonEmpty", "onChunkReadyToRender"}, at = @At("HEAD"), cancellable = true)
	private void damascium$isSearching(CallbackInfo ci) {
		if (Engine.current() != null) {
			ci.cancel();
		}
	}

	@Inject(method = "endFrame", at = @At("HEAD"))
	private void damascium$endFrame(CallbackInfo ci) {
		if (Engine.current() != null) {
			Engine.current().endFrame();
		}
		if (!Preview.isDrawing()) {
			FarPainter.endFrame();
			Mood.endFrame();
		}
	}

	@Inject(method = "isSectionCompiledAndVisible", at = @At("HEAD"), cancellable = true)
	private void damascium$isReady(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
		if (Engine.current() != null) {
			result.setReturnValue(Engine.current().isReady(pos));
		}
	}

	@Inject(method = "hasRenderedAllSections", at = @At("HEAD"), cancellable = true)
	private void damascium$isComplete(CallbackInfoReturnable<Boolean> result) {
		if (Engine.current() != null) {
			result.setReturnValue(Engine.current().isViewComplete());
		}
	}
}
