package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.PackModels;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reads the models of the packs before Minecraft makes its own. */
@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
	@Inject(method = "reload", at = @At("HEAD"))
	private void damascium$load(CallbackInfoReturnable<CompletableFuture<Void>> cir,
			@Local(argsOnly = true) PreparableReloadListener.SharedState reload) {
		PackModels.load(reload.resourceManager());
	}
}
