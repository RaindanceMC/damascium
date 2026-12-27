package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The sky can have the same color in all biomes. */
@Mixin(EnvironmentAttributeSystem.class)
abstract class BiomeLayerMixin {
	/** Leaves the color of the dimension. In the overworld that is the one of the plains. Time and weather come on top of it afterwards. */
	@ModifyReturnValue(
			method = {"lambda$addBiomeLayerForAttribute$0", "lambda$addBiomeLayerForAttribute$5", "method_76395"},
			at = @At("RETURN"))
	private static Object damascium$skyColor(Object ofBiomes, @Local(argsOnly = true) EnvironmentAttribute<?> attribute,
			@Local(argsOnly = true, ordinal = 0) Object ofDimension) {
		return attribute == EnvironmentAttributes.SKY_COLOR && !Settings.get().skyColors ? ofDimension : ofBiomes;
	}
}
