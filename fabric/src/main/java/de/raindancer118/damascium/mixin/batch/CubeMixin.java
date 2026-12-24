package de.raindancer118.damascium.mixin.batch;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;

/** Changes nothing. Damascium only sees what other mods change in a class if it has a mixin of its own there, see {@link Cubes}. */
@Mixin(ModelPart.Cube.class)
abstract class CubeMixin {}
