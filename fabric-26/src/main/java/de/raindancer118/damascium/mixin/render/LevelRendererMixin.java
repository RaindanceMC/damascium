package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.horizon.GameAround;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Camera;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.LeavesBlock;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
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
	private TextureManager textureManager;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	@Final
	private WorldBorderRenderer worldBorderRenderer;
	@Shadow
	@Final
	private GameRenderer gameRenderer;
	@Unique
	private long damascium$cameraSection;

	@Shadow
	public abstract void resetLevelRenderData();

	@Shadow
	public abstract void removeTransientBlocksInSection(long section, long read);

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
		if (!Engine.begin(level, this::removeTransientBlocksInSection, options)) {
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

	@Inject(method = {"prepareChunkRenders", "prepareChunkRendersIndirect"}, at = @At("HEAD"), cancellable = true)
	private void damascium$prepare(Matrix4fc view, boolean farFirst, CallbackInfoReturnable<ChunkSectionsToRender> result) {
		if (Engine.current() != null) {
			GpuTextureView atlas = Version.blocks(textureManager);
			var place = levelRenderState.cameraRenderState.pos;
			var terrain = Engine.current().prepare(new Matrix4f(view), place, atlas.getWidth(0), atlas.getHeight(0),
					gameRenderer.mainRenderTarget().width, gameRenderer.mainRenderTarget().height);
			terrain.goOnWith(GameAround.beyond(Engine.current(), view, Engine.current().projection(), place));
			result.setReturnValue(terrain);
		}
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
	private void damascium$isReady(BlockPos pos, long fade, CallbackInfoReturnable<Boolean> result) {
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
