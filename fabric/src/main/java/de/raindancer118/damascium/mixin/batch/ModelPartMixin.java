package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.batch.CubeHolder;
import de.raindancer118.damascium.batch.Cubes;
import de.raindancer118.damascium.batch.ModdedParts;
import de.raindancer118.damascium.batch.PartBatch;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws body parts with {@link PartBatch}, and notes if a mod has parts of its own kind. */
@Mixin(ModelPart.class)
abstract class ModelPartMixin implements CubeHolder {
	@Shadow
	@Final
	private List<ModelPart.Cube> cubes;
	@Unique
	private Cubes damascium$cubes;

	@Override
	public Cubes damascium$cubes() {
		damascium$cubes = Cubes.of(damascium$cubes, cubes);
		return damascium$cubes;
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$noteModdedPart(CallbackInfo ci) {
		if (((Object) this).getClass() != ModelPart.class) {
			ModdedParts.present = true;
		}
	}

	@Inject(method = "compile", at = @At("HEAD"), cancellable = true)
	private void damascium$draw(PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color, CallbackInfo ci) {
		if (Cubes.ARE_UNCHANGED && (cubes.isEmpty() || PartBatch.draw(to, pose, this, cubes, light, overlay, color))) {
			ci.cancel();
		}
	}
}
