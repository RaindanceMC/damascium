package de.raindancer118.damascium.mixin.sending;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Foreign;
import de.raindancer118.damascium.sending.Range;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.TrackedEntity.class)
abstract class TrackedEntityMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !Foreign.isChanged(ChunkMap.TrackedEntity.class, "damascium$ifItMatters");

	@WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;getEffectiveRange()I"))
	private int damascium$ifItMatters(ChunkMap.TrackedEntity self, Operation<Integer> range, @Local Vec3 way, @Local int chunks) {
		return damascium$MINECRAFTS && Range.isTooFar(way, chunks) ? 0 : range.call(self);
	}

	@WrapOperation(method = "getEffectiveRange", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getIndirectPassengers()Ljava/lang/Iterable;"))
	private Iterable<Entity> damascium$ifAnybodyRides(Entity entity, Operation<Iterable<Entity>> riders) {
		return entity.getPassengers().isEmpty() ? List.of() : riders.call(entity);
	}
}
