package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Submitted;
import de.raindancer118.damascium.shading.VertexMarks;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FlameFeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.LeashFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.feature.ShadowFeatureRenderer;
import net.minecraft.client.renderer.feature.ShapeOutlineFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft notes down what there is to draw and draws it later, sorted. So each note remembers what it belongs to. */
@Mixin({BlockModelFeatureRenderer.Submit.class, CustomFeatureRenderer.Submit.class, FlameFeatureRenderer.Submit.class,
		ItemFeatureRenderer.Submit.class, LeashFeatureRenderer.Submit.class, ModelFeatureRenderer.Submit.class,
		MovingBlockFeatureRenderer.Submit.class, NameTagFeatureRenderer.Submit.class, QuadParticleFeatureRenderer.Submit.class,
		ShadowFeatureRenderer.Submit.class, ShapeOutlineFeatureRenderer.Submit.class, TextFeatureRenderer.Submit.class})
abstract class SubmitsMixin {
	/** Null without a pack. */
	@Unique
	private VertexMarks.Run damascium$owner;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$note(CallbackInfo ci) {
		damascium$owner = Submitted.now();
	}

	/** Whoever builds its vertices asks for one of these first. */
	@Inject(method = {"pose", "particles"}, at = @At("HEAD"))
	private void damascium$goOn(CallbackInfoReturnable<?> ci) {
		Submitted.goOn(damascium$owner);
	}
}
