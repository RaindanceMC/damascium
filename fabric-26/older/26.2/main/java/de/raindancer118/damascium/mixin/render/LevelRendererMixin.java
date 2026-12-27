package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Camera;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import net.minecraft.client.resources.model.ModelManager;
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
	private ModelManager modelManager;
	@Shadow
	@Final
	private WorldBorderRenderer worldBorderRenderer;
	@Unique
	private long damascium$cameraSection;

	@Shadow
	public abstract void resetLevelRenderData();

	@Inject(method = "resetLevelRenderData", at = @At("HEAD"))
	private void damascium$end(CallbackInfo ci) {
		Engine.end();
	}

	@Inject(method = "invalidateCompiledGeometry", at = @At("HEAD"), cancellable = true)
	private void damascium$begin(ClientLevel level, Options options, Camera camera, BlockColors colors, CallbackInfo ci) {
		if (Engine.isMissing()) {
			Engine.end();
			return;
		}
		Engine.handOver();
		resetLevelRenderData();
		if (!Engine.begin(level, (section, read) -> {
		}, options)) {
			return;
		}
		((LevelRenderer) (Object) this).cloudRenderer().markForRebuild();
		LeavesBlock.setCutoutLeaves(options.cutoutLeaves().get());
		ci.cancel();
	}

	@Inject(method = "repositionCamera", at = @At("HEAD"), cancellable = true)
	private void damascium$move(CameraRenderState camera, CallbackInfo ci) {
		if (Engine.current() == null) {
			return;
		}
		long section = SectionPos.asLong(BlockPos.containing(camera.pos));
		if (section != damascium$cameraSection) {
			damascium$cameraSection = section;
			worldBorderRenderer.invalidate();
		}
		ci.cancel();
	}

	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(Lnet/minecraft/client/renderer/state/level/CameraRenderState;ILnet/minecraft/client/renderer/state/level/ChunkLoadingRenderState;)V"))
	private boolean damascium$searches(SectionOcclusionGraph graph, CameraRenderState camera, int fov, ChunkLoadingRenderState chunks) {
		return Engine.current() == null;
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
