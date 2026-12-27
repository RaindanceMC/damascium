package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.PlainTint;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;

/** Falling and pushed blocks ask their one biome and not the level. */
@Mixin(MovingBlockRenderState.class)
abstract class MovingBlockRenderStateMixin {
	@WrapMethod(method = "getBlockTint")
	private int damascium$tint(BlockPos pos, ColorResolver resolver, Operation<Integer> ofBiome) {
		int plain = Settings.get().biomeColors ? -1 : PlainTint.of(resolver);
		return plain == -1 ? ofBiome.call(pos, resolver) : plain;
	}
}
