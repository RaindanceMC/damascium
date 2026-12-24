package de.raindancer118.damascium.mixin.world.biome;

import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.SingleBiome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeManager.class)
abstract class BiomeManagerMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !ForeignMixins.isChanged(BiomeManager.class, "damascium$ifThereIsOnlyOne");
	@Shadow
	@Final
	private BiomeManager.NoiseBiomeSource noiseBiomeSource;

	@Inject(method = "getBiome", at = @At("HEAD"), cancellable = true)
	private void damascium$ifThereIsOnlyOne(BlockPos pos, CallbackInfoReturnable<Holder<Biome>> cir) {
		if (damascium$MINECRAFTS && noiseBiomeSource instanceof ServerLevel level) {
			var only = SingleBiome.find((SingleBiome.Loaded) level.getChunkSource(), pos.getX(), pos.getY(), pos.getZ());
			if (only != null) {
				cir.setReturnValue(only);
			}
		}
	}
}
