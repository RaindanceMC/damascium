package de.raindancer118.damascium.mixin.world;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;

/** Changes nothing. Without a mixin of its own, Damascium would never see what others do in there. */
@Mixin({BlockBehaviour.class, Block.class, CrossCollisionBlock.class, FenceBlock.class, FenceGateBlock.class, WallBlock.class})
abstract class ShapedBlocksMixin {
}
