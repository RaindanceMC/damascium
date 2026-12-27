package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.engine.Pipelines;
import java.util.List;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Without our pipelines the game goes on, only without our engine. */
@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@WrapWithCondition(
			method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
			at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean damascium$isNeeded(List<?> failed, Object location) {
		return !Pipelines.gaveUp((Identifier) location);
	}

	@Inject(
			method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
			at = @At("TAIL"))
	private void damascium$look(ShaderManager.Configs shaders, ResourceManager resources, ProfilerFiller profiler, CallbackInfo ci) {
		Pipelines.look(((ShaderManager) (Object) this)::getShader);
	}
}
