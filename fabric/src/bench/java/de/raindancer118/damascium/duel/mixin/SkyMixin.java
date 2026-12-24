package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.duel.SkyProbe;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets {@link SkyProbe} look at the picture after each step of a frame. */
@Mixin(LevelRenderer.class)
abstract class SkyMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void duel$begin(CallbackInfo info) {
		SkyProbe.beginFrame();
		SkyProbe.mark("start", "");
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V"))
	private void duel$mark(ProfilerFiller profiler, String step, Operation<Void> next) {
		SkyProbe.mark("before", step);
		next.call(profiler, step);
	}

	@Inject(method = "renderSectionLayer", at = @At("HEAD"))
	private void duel$beginLayer(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo info) {
		SkyProbe.mark("before layer", layer);
	}

	@Inject(method = "renderSectionLayer", at = @At("RETURN"))
	private void duel$endLayer(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo info) {
		SkyProbe.mark("after layer", layer);
	}

	@Inject(method = "renderSky", at = @At("RETURN"))
	private void duel$endSky(CallbackInfo info) {
		SkyProbe.mark("after sky", "");
	}

	@Inject(method = "renderLevel", at = @At("RETURN"))
	private void duel$end(CallbackInfo info) {
		SkyProbe.mark("end", "");
	}

	@WrapOperation(
			method = "renderSky",
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"))
	private void duel$probe(VertexBuffer disc, Matrix4f view, Matrix4f projection, ShaderInstance shader, Operation<Void> draw) {
		if (SkyProbe.due()) {
			SkyProbe.report(shader, ((VertexBufferAccessor) disc).duel$array());
			System.out.println("  view " + view + " projection " + projection);
		}
		draw.call(disc, view, projection, shader);
		SkyProbe.mark("after disc", "");
	}
}
