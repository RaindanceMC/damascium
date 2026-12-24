package de.raindancer118.damascium.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Damascium;
import de.raindancer118.damascium.Toggles;
import de.raindancer118.damascium.lod.ShaderSplit;
import de.raindancer118.damascium.lod.SplitProgram;
import de.raindancer118.damascium.lod.WaterShader;
import net.irisshaders.iris.compat.dh.IrisLodRenderProgram;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BufferBlendOverride;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Splits the program for LODs into one that only stores what is visible and one that lights it, so that no pixel is lit twice. Water that
 * is fully transparent is not shaded at all.
 */
@Mixin(value = IrisLodRenderProgram.class, remap = false)
abstract class IrisLodRenderProgramMixin implements SplitProgram {
	@Shadow
	@Final
	private int id;

	@Unique
	private Parts damascium$parts = new Parts(false, null, null, null, 0, 0, false);
	@Unique
	private Uniforms damascium$uniforms;

	@WrapOperation(method = "createProgram", at = @At(value = "NEW", target = "net/irisshaders/iris/compat/dh/IrisLodRenderProgram"))
	private static IrisLodRenderProgram damascium$split(String name, boolean shadow, boolean translucent, BlendModeOverride blend,
			BufferBlendOverride[] bufferBlend, String vertex, String tessControl, String tessEval, String geometry, String fragment,
			CustomUniforms uniforms, IrisRenderingPipeline pipeline, Operation<IrisLodRenderProgram> create) {
		if (translucent && !shadow && damascium$zeroAlphaVanishes(blend) && bufferBlend.length == 0 && Toggles.lodWater) {
			var shorter = WaterShader.skipInvisible(fragment);
			Damascium.LOG.info("{}: {}", name,
					shorter.equals(fragment) ? "unknown shader, LOD water stays as it is" : "invisible LOD water is not shaded");
			fragment = shorter;
		}
		var program = create.call(name, shadow, translucent, blend, bufferBlend, vertex, tessControl, tessEval, geometry, fragment,
				uniforms, pipeline);
		boolean plain = tessControl == null && tessEval == null && geometry == null;
		boolean keepsPositions = plain && ShaderSplit.keepsPositions(vertex);
		var parts = new Parts(keepsPositions, null, null, null, 0, 0, false);
		if (plain && !shadow && !translucent && blend == null && bufferBlend.length == 0) {
			var split = ShaderSplit.of(vertex, fragment);
			if (split.isPresent()) {
				var source = split.get();
				IrisLodRenderProgram record = null;
				IrisLodRenderProgram fading = null;
				try {
					record = create.call(name + "_damascium_record", false, false, null, bufferBlend, source.geometryVertex(), null, null,
							null, source.geometryFragment(), uniforms, pipeline);
					fading = create.call(name + "_damascium_fading", false, false, null, bufferBlend, source.geometryVertex(), null, null,
							null, source.fadingFragment(), uniforms, pipeline);
					var light = create.call(name + "_damascium_light", false, false, null, bufferBlend, source.lightVertex(), null, null,
							null, source.lightFragment(), uniforms, pipeline);
					parts = new Parts(keepsPositions, record, fading, light, source.hiddenUntil(), source.solidFrom(), source.waits());
				} catch (RuntimeException failure) {
					if (record != null) {
						record.free();
					}
					if (fading != null) {
						fading.free();
					}
					Damascium.LOG.warn("Could not split {}, its LODs render the usual way", name, failure);
				}
			}
			Damascium.LOG.info("{}: {}", name,
					parts.light() == null ? "unknown shader, LOD lighting stays as it is" : "LOD pixels are lit once");
		}
		((SplitProgram) program).damascium$parts(parts);
		return program;
	}

	@Unique
	private static boolean damascium$zeroAlphaVanishes(BlendModeOverride blend) {
		if (blend == null) {
			return true;
		}
		var mode = ((BlendOverrideAccessor) blend).damascium$mode();
		return mode != null && WaterShader.zeroAlphaVanishes(mode.srcRgb(), mode.dstRgb(), mode.dstAlpha());
	}

	@Inject(method = "fillUniformData", at = @At("HEAD"))
	private void damascium$remember(Matrix4fc projection, Matrix4fc modelView, int worldYOffset, float partialTicks, CallbackInfo ci) {
		damascium$uniforms = new Uniforms(new Matrix4f(projection), new Matrix4f(modelView), worldYOffset, partialTicks);
	}

	@Inject(method = "free", at = @At("HEAD"))
	private void damascium$freeParts(CallbackInfo ci) {
		if (damascium$parts.light() != null) {
			damascium$parts.geometry().free();
			damascium$parts.fading().free();
			damascium$parts.light().free();
		}
	}

	@Override
	public Parts damascium$parts() {
		return damascium$parts;
	}

	@Override
	public void damascium$parts(Parts parts) {
		damascium$parts = parts;
	}

	@Override
	public Uniforms damascium$uniforms() {
		return damascium$uniforms;
	}

	@Override
	public int damascium$id() {
		return id;
	}
}
