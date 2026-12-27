package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuSurface;
import de.raindancer118.damascium.Settings;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While the world is drawn with fewer pixels, everybody who asks for the main render target gets the smaller one. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	/** Shows a late picture at once instead of waiting for the next turn of the monitor. */
	@WrapOperation(
			method = "renderFrame",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/device/GpuSurface$PresentMode;getSupportedVsyncMode(Ljava/util/Collection;Z)Lcom/mojang/renderpearl/api/device/GpuSurface$PresentMode;"))
	private GpuSurface.PresentMode damascium$adaptive(Collection<GpuSurface.PresentMode> supported, boolean isOn,
			Operation<GpuSurface.PresentMode> choose) {
		return isOn && Settings.get().adaptiveSync && supported.contains(GpuSurface.PresentMode.FIFO_RELAXED)
				? GpuSurface.PresentMode.FIFO_RELAXED
				: choose.call(supported, isOn);
	}
}
