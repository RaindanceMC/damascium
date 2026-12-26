package de.raindancer118.damascium.mixin.horizon;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FarLook;
import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fog and sky look as if the render distance went as far as the {@link Horizon}. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyVariable(method = "setupFog", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static float damascium$moveFog(float distance, Camera camera, FogRenderer.FogMode mode, float before, boolean isThick) {
		return isThick || !Horizon.isInPlaceOfChunks() ? distance
				: Math.max(distance, mode == FogRenderer.FogMode.FOG_SKY ? Horizon.reachOfSky() : Horizon.reach());
	}

	/** Only where the fog would be that at the end of the view. See docs/proof/horizon.md, 8. */
	@Inject(method = "setupFog", at = @At("RETURN"))
	private static void damascium$addHaze(Camera camera, FogRenderer.FogMode mode, float distance, boolean isThick, float partialTick,
			CallbackInfo ci) {
		var settings = Settings.get();
		float reach = Horizon.reach();
		if (mode != FogRenderer.FogMode.FOG_TERRAIN || isThick || !settings.fog || !Horizon.isInPlaceOfChunks()
				|| RenderSystem.getShaderFogEnd() != reach) {
			return;
		}
		float start = FarLook.fogStart(settings,
				SectionPos.sectionToBlockCoord(Minecraft.getInstance().options.getEffectiveRenderDistance()));
		float end = FarLook.fogEnd(settings, start, reach);
		if (end != Details.NO_FOG) {
			RenderSystem.setShaderFogStart(start);
			RenderSystem.setShaderFogEnd(end);
		}
	}

	/**
	 * Packs that know of far terrain expect no other fog in clear air. Minecraft's would end with the chunks and hide what is behind them.
	 */
	@Inject(method = "setupFog", at = @At("RETURN"))
	private static void damascium$leaveToPack(Camera camera, FogRenderer.FogMode mode, float distance, boolean isThick, float partialTick,
			CallbackInfo ci) {
		if (mode == FogRenderer.FogMode.FOG_TERRAIN && !isThick && camera.getFluidInCamera() == FogType.NONE && Horizon.isInFogOfPack()
				&& RenderSystem.getShaderFogEnd() == distance) {
			RenderSystem.setShaderFogStart(Details.NO_FOG);
			RenderSystem.setShaderFogEnd(2 * Details.NO_FOG);
		}
	}

	@ModifyVariable(method = "setupColor", at = @At("HEAD"), argsOnly = true)
	private static int damascium$clearSky(int renderDistance) {
		return Horizon.isInPlaceOfChunks() ? Math.max(renderDistance, SectionPos.blockToSectionCoord(Horizon.reachOfSky()))
				: renderDistance;
	}
}
