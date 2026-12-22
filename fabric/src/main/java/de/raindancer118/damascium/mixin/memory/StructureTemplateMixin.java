package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.memory.SmallPositions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructureTemplate.class)
abstract class StructureTemplateMixin {
	@WrapOperation(method = "loadPalette", at = @At(value = "NEW", target = "(III)Lnet/minecraft/core/BlockPos;"))
	private BlockPos damascium$share(int x, int y, int z, Operation<BlockPos> original) {
		return SmallPositions.of(x, y, z);
	}
}
