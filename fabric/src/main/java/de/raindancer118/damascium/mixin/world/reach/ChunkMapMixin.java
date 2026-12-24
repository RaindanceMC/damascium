package de.raindancer118.damascium.mixin.world.reach;

import de.raindancer118.damascium.world.Reach;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Shadow
	@Final
	private ChunkMap.DistanceManager distanceManager;

	@ModifyArg(method = "setServerViewDistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"), index = 2)
	private int damascium$further(int most) {
		return Math.max(most, ((Reach.Keeper) distanceManager).damascium$most());
	}
}
