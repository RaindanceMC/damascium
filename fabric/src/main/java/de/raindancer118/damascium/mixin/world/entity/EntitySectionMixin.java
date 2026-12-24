package de.raindancer118.damascium.mixin.world.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.NearbyEntities;
import de.raindancer118.damascium.world.SolidEntities;
import java.util.Iterator;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts the solid entities of each section for {@link NearbyEntities} and makes going through its entities cheaper. */
@Mixin(EntitySection.class)
abstract class EntitySectionMixin<T extends EntityAccess> implements NearbyEntities.Counted {
	@Unique
	private int damascium$solidCount;

	@Override
	public int damascium$solidCount() {
		return damascium$solidCount;
	}

	@Inject(method = "add", at = @At("RETURN"))
	private void damascium$countAdded(T entity, CallbackInfo ci) {
		if (SolidEntities.isSolid(entity)) {
			damascium$solidCount++;
		}
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void damascium$countRemoved(T entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && SolidEntities.isSolid(entity)) {
			damascium$solidCount--;
		}
	}

	/** Takes the iterator of the list itself instead of three wrappers around it. Only this loop gets to see it. */
	@WrapOperation(
			method = "getEntities(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ClassInstanceMultiMap;iterator()Ljava/util/Iterator;"))
	private Iterator<T> damascium$iterateList(ClassInstanceMultiMap<T> entities, Operation<Iterator<T>> original) {
		return entities.allInstances.iterator();
	}
}
