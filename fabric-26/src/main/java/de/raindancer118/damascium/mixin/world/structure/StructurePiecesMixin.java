package de.raindancer118.damascium.mixin.world.structure;

import de.raindancer118.damascium.ForeignMixins;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Asks for the whole structure before its pieces. */
@Mixin(StructureManager.class)
abstract class StructurePiecesMixin {
	@Unique
	private static final boolean damascium$IS_UNCHANGED = !ForeignMixins.isChanged(StructureManager.class, "damascium$firstTheWhole");

	/** Trial chambers and ancient cities have hundreds of pieces. Theorem 25 of docs/proof/world.md. */
	@Inject(
			method = "structureHasPieceAt(IIILnet/minecraft/world/level/levelgen/structure/StructureStart;)Z",
			at = @At("HEAD"),
			cancellable = true)
	private void damascium$firstTheWhole(int x, int y, int z, StructureStart start, CallbackInfoReturnable<Boolean> cir) {
		if (damascium$IS_UNCHANGED && start.getStructure() instanceof JigsawStructure && !start.getBoundingBox().isInside(x, y, z)) {
			cir.setReturnValue(false);
		}
	}
}
