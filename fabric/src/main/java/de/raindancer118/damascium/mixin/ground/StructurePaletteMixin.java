package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A template remembers where its blocks of one kind are. Now somebody may plan a structure while the same one is built elsewhere, and both
 * ask for that.
 */
@Mixin(StructureTemplate.Palette.class)
abstract class StructurePaletteMixin {
	@WrapMethod(method = "blocks(Lnet/minecraft/world/level/block/Block;)Ljava/util/List;")
	private synchronized List<StructureTemplate.StructureBlockInfo> damascium$oneAfterTheOther(Block block,
			Operation<List<StructureTemplate.StructureBlockInfo>> original) {
		return original.call(block);
	}
}
