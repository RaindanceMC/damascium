package de.raindancer118.damascium.mixin.memory;

import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes the memory of which parts belong to which state safe for several threads. Those that build chunks ask at once, and with
 * {@link MultiPartMixin} all states of a block ask the same model. Minecraft's map can break if it grows meanwhile.
 */
@Mixin(MultiPartBakedModel.class)
abstract class MultiPartBakedModelMixin {
	@Shadow
	@Final
	@Mutable
	private Map<BlockState, BitSet> selectorCache;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$shareSafely(CallbackInfo ci) {
		selectorCache = new ConcurrentHashMap<>();
	}
}
