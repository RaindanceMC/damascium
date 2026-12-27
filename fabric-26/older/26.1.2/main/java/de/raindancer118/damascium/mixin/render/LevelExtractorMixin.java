package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.VisibleBlockEntities;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells the engine what changes. Until 26.2 one class did all of it, see {@link LevelRendererMixin} for the rest. */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class LevelExtractorMixin {
	@Shadow
	@Final
	private BlockEntityRenderDispatcher blockEntityRenderDispatcher;
	@Shadow
	@Final
	private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;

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
		Engine.current().blockEntities(blockEntity -> {
			var state = VisibleBlockEntities.extract(blockEntityRenderDispatcher, blockEntity, partialTicks,
					damascium$cracks(blockEntity.getBlockPos(), at));
			if (state != null) {
				into.blockEntityRenderStates.add(state);
			}
		});
	}

	@Unique
	private ModelFeatureRenderer.CrumblingOverlay damascium$cracks(BlockPos pos, Vec3 camera) {
		var progress = destructionProgress.isEmpty() ? null : destructionProgress.get(pos.asLong());
		if (progress == null || progress.isEmpty()) {
			return null;
		}
		var pose = new PoseStack();
		pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		return new ModelFeatureRenderer.CrumblingOverlay(progress.last().getProgress(), pose.last());
	}

	@Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void damascium$changed(int x, int y, int z, boolean byPlayer, CallbackInfo ci) {
		if (Engine.current() != null) {
			Engine.current().sectionChanged(x, y, z, byPlayer);
			ci.cancel();
		}
	}

	@Inject(method = "countRenderedSections", at = @At("HEAD"), cancellable = true)
	private void damascium$count(CallbackInfoReturnable<Integer> result) {
		if (Engine.current() != null) {
			result.setReturnValue(Engine.current().drawnSections());
		}
	}
}
