package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.memory.EmptyStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets sections with a single kind of block share their storage, see {@link EmptyStorage}. */
@Mixin(PalettedContainer.Configuration.class)
abstract class PalettedContainerConfigurationMixin {
	@WrapOperation(method = "createData", at = @At(value = "NEW", target = "net/minecraft/util/ZeroBitStorage"))
	private ZeroBitStorage damascium$shareEmpty(int size, Operation<ZeroBitStorage> original) {
		return EmptyStorage.of(size);
	}
}
