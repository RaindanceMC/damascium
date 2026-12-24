package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.engine.ShadowProof;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the proof of lemma 38 look at the whole shadow map. What lemma 7 leaves out is another question. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.ShadowMapRenderer")
abstract class ShadowMapRendererMixin {
	@ModifyExpressionValue(
			method = "choose",
			at = @At(
					value = "INVOKE",
					target = "Lde/raindancer118/damascium/engine/ShadowVolume;planes(Lorg/joml/Matrix4f;Lorg/joml/Vector3f;)[Lorg/joml/Vector4f;"))
	private Vector4f[] duel$wholeMap(Vector4f[] planes) {
		return ShadowProof.IS_WANTED ? new Vector4f[0] : planes;
	}
}
