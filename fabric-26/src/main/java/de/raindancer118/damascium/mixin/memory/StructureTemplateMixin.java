package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.memory.PositionPool;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the parts of buildings share equal positions, see {@link PositionPool}. */
@Mixin(StructureTemplate.class)
abstract class StructureTemplateMixin {
	/** What loadPalette does with each block. */
	@WrapOperation(
			method = {"lambda$loadPalette$0", "lambda$loadPalette$8", "method_68334"},
			at = @At(value = "NEW", target = "(III)Lnet/minecraft/core/BlockPos;"))
	private static BlockPos damascium$share(int x, int y, int z, Operation<BlockPos> original) {
		return PositionPool.of(x, y, z);
	}
}
