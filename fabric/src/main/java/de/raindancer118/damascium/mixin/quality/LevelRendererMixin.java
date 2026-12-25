package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Mood;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.ParticleOptions;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rain, splashes and the sky with its sun, moon and stars can be switched off one by one. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow
	private ClientLevel level;

	@WrapWithCondition(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"))
	private boolean damascium$rain(LevelRenderer renderer, LightTexture light, float partialTick, double x, double y, double z) {
		return Settings.get().rain;
	}

	@ModifyExpressionValue(
			method = "renderSnowAndRain",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;useFancyGraphics()Z"))
	private boolean damascium$rainReach(boolean isFancy) {
		int wish = Settings.get().rainReach;
		return wish == 0 ? isFancy : wish == 2;
	}

	@WrapWithCondition(
			method = "tickRain",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$splash(ClientLevel level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return Settings.get().rainSplashes;
	}

	@WrapWithCondition(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V"))
	private boolean damascium$sky(LevelRenderer renderer, Matrix4f view, Matrix4f projection, float partialTick, Camera camera,
			boolean foggy, Runnable fog) {
		return Settings.get().sky;
	}

	/** The first one is the glow of the sunrise. */
	@WrapOperation(
			method = "renderSky",
			at = @At(
					value = "INVOKE",
					ordinal = 1,
					target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
	private void damascium$sun(MeshData mesh, Operation<Void> draw) {
		damascium$drawIf(Settings.get().sun, mesh, draw);
	}

	@WrapOperation(
			method = "renderSky",
			at = @At(
					value = "INVOKE",
					ordinal = 2,
					target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
	private void damascium$moon(MeshData mesh, Operation<Void> draw) {
		damascium$drawIf(Settings.get().moon, mesh, draw);
	}

	@Unique
	private static void damascium$drawIf(boolean isShown, MeshData mesh, Operation<Void> draw) {
		if (isShown) {
			draw.call(mesh);
		} else {
			mesh.close();
		}
	}

	@ModifyExpressionValue(
			method = "renderSky",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
	private float damascium$stars(float brightness) {
		return Settings.get().stars ? brightness : 0;
	}

	/** Not reached if a mod draws a sky of its own. */
	@Inject(method = "renderSky", at = @At("TAIL"))
	private void damascium$overhead(Matrix4f view, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fog,
			CallbackInfo ci) {
		Mood.drawSky(level, view, projection);
	}
}
