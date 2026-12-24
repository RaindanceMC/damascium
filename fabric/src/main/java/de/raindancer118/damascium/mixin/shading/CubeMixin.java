package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.shading.CubeWriter;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a cube write all of its vertices at once instead of one by one, see {@link CubeWriter}. */
@Mixin(ModelPart.Cube.class)
abstract class CubeMixin {
	/** Not if another mod bends the cubes. */
	@Unique
	private static final boolean damascium$ALONE = !ForeignMixins.isChanged(ModelPart.Cube.class, "damascium$write");
	@Shadow
	@Final
	private ModelPart.Polygon[] polygons;

	@Inject(method = "compile", at = @At("HEAD"), cancellable = true)
	private void damascium$write(PoseStack.Pose pose, VertexConsumer to, int light, int overlay, int color, CallbackInfo ci) {
		if (Frame.isDrawing() && damascium$ALONE && to instanceof CubeWriter.Target target
				&& target.damascium$write(polygons, pose, light, overlay, color)) {
			ci.cancel();
		}
	}
}
