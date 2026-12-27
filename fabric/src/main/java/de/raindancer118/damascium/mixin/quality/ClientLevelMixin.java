package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.PlainTint;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sky, grass, leaves and water can have the same color in every biome. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@ModifyExpressionValue(
			method = "getSkyColor",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$skyColor(Vec3 ofBiomes) {
		return Settings.get().skyColors ? ofBiomes : Vec3.fromRGB24(Details.SKY);
	}

	/** Chunks ask {@link de.raindancer118.damascium.engine.Region} instead. */
	@WrapMethod(method = "getBlockTint")
	private int damascium$tint(BlockPos pos, ColorResolver resolver, Operation<Integer> ofBiomes) {
		int plain = Settings.get().biomeColors ? -1 : PlainTint.of(resolver);
		return plain == -1 ? ofBiomes.call(pos, resolver) : plain;
	}
}
