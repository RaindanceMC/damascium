package de.raindancer118.damascium.mixin.batch;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;

/** Changes nothing. Without a mixin of its own, Damascium would never see what others do in there. */
@Mixin(ModelPart.Cube.class)
abstract class CubeMixin {
}
