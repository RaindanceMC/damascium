package de.raindancer118.damascium.duel.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.duel.GpuTimer;
import net.minecraft.util.profiling.InactiveProfiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Splits up a frame by the names that Minecraft gives its parts: {@code -Dduel.split=true}. */
@Mixin(InactiveProfiler.class)
abstract class InactiveProfilerMixin {
	@Unique
	private static final boolean duel$SPLIT = Boolean.getBoolean("duel.split");

	@Inject(method = {"push(Ljava/lang/String;)V", "popPush(Ljava/lang/String;)V"}, at = @At("HEAD"))
	private void duel$part(String name, CallbackInfo ci) {
		if (duel$SPLIT && RenderSystem.isOnRenderThread()) {
			GpuTimer.part(name);
		}
	}
}
