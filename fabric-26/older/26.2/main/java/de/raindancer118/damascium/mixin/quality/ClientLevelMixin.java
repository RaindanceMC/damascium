package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.PlainTint;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sky, grass, leaves and water can have the same color in every biome. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** Chunks ask {@link de.raindancer118.damascium.engine.Region} instead. */
	@WrapMethod(method = "getBlockTint")
	private int damascium$tint(BlockPos pos, ColorResolver resolver, Operation<Integer> ofBiomes) {
		int plain = Settings.get().biomeColors ? -1 : PlainTint.of(resolver);
		return plain == -1 ? ofBiomes.call(pos, resolver) : plain;
	}

	/** NeoForge may have two methods of that name. */
	@Inject(method = "addBreakingBlockEffect*", at = @At("HEAD"), cancellable = true)
	private void damascium$breaking(CallbackInfo ci) {
		if (!Settings.get().breakingBlocks) {
			ci.cancel();
		}
	}

	@Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
	private void damascium$broken(CallbackInfo ci) {
		if (!Settings.get().brokenBlocks) {
			ci.cancel();
		}
	}

	@WrapWithCondition(
			method = "tickWeatherEffects",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$splash(ClientLevel level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return Settings.get().rainSplashes;
	}
}
