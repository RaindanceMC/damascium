package de.raindancer118.damascium.toys;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import other.Toy;

@Mixin(value = Toy.class, priority = 1100)
abstract class LateToyMixin {
	@WrapOperation(method = "betweenOurs", at = @At(value = "INVOKE", target = "Lother/Toy;size()I"))
	private int ownLate(Toy toy, Operation<Integer> size) {
		return size.call(toy);
	}
}
