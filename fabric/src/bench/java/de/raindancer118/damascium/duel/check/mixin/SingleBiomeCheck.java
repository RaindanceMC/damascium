package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Compare;
import de.raindancer118.damascium.world.SingleBiome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The biome of a block that has only one kind around it. */
@Mixin(value = SingleBiome.class, remap = false)
abstract class SingleBiomeCheck {
	@Inject(method = "find", at = @At("RETURN"))
	private static void duel$found(SingleBiome.Loaded chunks, int x, int y, int z, CallbackInfoReturnable<Holder<Biome>> cir) {
		Compare.biome((ServerChunkCache) chunks, new BlockPos(x, y, z), cir.getReturnValue());
	}
}
