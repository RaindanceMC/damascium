package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.quality.DistanceFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The fog at the edge of the render distance can begin earlier or be switched off. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyReturnValue(method = "setupFog", at = @At("RETURN"))
	private FogData damascium$end(FogData fog) {
		if (Horizon.isInPlaceOfChunks()) {
			int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
			DistanceFog.changeWithLand(fog, Settings.get(), SectionPos.sectionToBlockCoord(chunks));
		} else {
			DistanceFog.change(fog, Settings.get());
		}
		return fog;
	}
}
