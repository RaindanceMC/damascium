package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.duel.GpuTimer;
import de.raindancer118.damascium.duel.Reveal;
import de.raindancer118.damascium.duel.Twin;
import de.raindancer118.damascium.engine.PlainPasses;
import de.raindancer118.damascium.engine.RainProof;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Splits up a frame into sky, terrain and clouds, and keeps still what would make two pictures differ. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** With -Dduel.flat=true no terrain gets any pixels, what remains is the price of its corners. */
	@Unique
	private static final boolean duel$FLAT = Boolean.getBoolean("duel.flat");
	/** For comparing pictures the clouds stand still, like all textures. */
	@Unique
	private static final boolean duel$COUNT = Boolean.getBoolean("duel.count");
	/** Players move between ticks even in a frozen world, and two ways to draw them could not be compared. */
	@Unique
	private static final boolean duel$TWIN = System.getProperty("duel.twin") != null;
	/** To make them for every frame would be a good part of what is measured. */
	@Unique
	private static final Map<RenderType, String> duel$LAYER_NAMES = new IdentityHashMap<>();

	@Shadow
	private int ticks;

	@ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true)
	private float duel$stillClouds(float partialTick) {
		if (duel$COUNT) {
			ticks = 5000;
			return 0;
		}
		return partialTick;
	}

	@ModifyVariable(method = "renderEntity", at = @At("HEAD"), argsOnly = true)
	private float duel$stillPlayers(float partialTick) {
		return duel$TWIN ? 1 : partialTick;
	}

	@Inject(method = "renderLevel", at = @At("RETURN"))
	private void duel$afterWorld(CallbackInfo ci) {
		Reveal.afterWorld();
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"))
	private void duel$clouds(LevelRenderer self, PoseStack pose, Matrix4f view, Matrix4f projection, float partialTick, double x, double y,
			double z, Operation<Void> draw) {
		if (Reveal.bare) {
			return;
		}
		GpuTimer.beginPass("clouds");
		draw.call(self, pose, view, projection, partialTick, x, y, z);
		GpuTimer.endPass();
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V"))
	private void duel$sky(LevelRenderer self, Matrix4f view, Matrix4f projection, float partialTick, Camera camera, boolean foggy,
			Runnable fog, Operation<Void> draw) {
		if (Reveal.bare) {
			return;
		}
		GpuTimer.beginPass("sky");
		draw.call(self, view, projection, partialTick, camera, foggy, fog);
		GpuTimer.endPass();
	}

	@Unique
	private static String duel$layerName(RenderType type) {
		return "terrain " + type.toString().replaceAll("RenderType\\[(\\w+):.*", "$1");
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
	private void duel$layer(LevelRenderer self, RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection,
			Operation<Void> draw) {
		GpuTimer.beginPass(duel$LAYER_NAMES.computeIfAbsent(type, LevelRendererMixin::duel$layerName));
		if (duel$FLAT) {
			GL11C.glEnable(GL30C.GL_RASTERIZER_DISCARD);
		}
		long start = System.nanoTime();
		draw.call(self, type, x, y, z, view, projection);
		GpuTimer.cpu("terrain", System.nanoTime() - start);
		if (duel$FLAT) {
			GL11C.glDisable(GL30C.GL_RASTERIZER_DISCARD);
		}
		GpuTimer.endPass();
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V"))
	private void duel$setup(LevelRenderer self, Camera camera, Frustum frustum, boolean captured, boolean spectator,
			Operation<Void> setup) {
		GpuTimer.beginPass("setup");
		long start = System.nanoTime();
		setup.call(self, camera, frustum, captured, spectator);
		if (Twin.isPack() && PlainPasses.current != null) {
			PlainPasses.current.drawShadows(camera.getPosition());
		}
		GpuTimer.cpu("setup", System.nanoTime() - start);
		GpuTimer.endPass();
	}

	@Inject(method = "renderSnowAndRain", at = @At("RETURN"))
	private void duel$afterRain(CallbackInfo ci) {
		RainProof.finish();
	}
}
