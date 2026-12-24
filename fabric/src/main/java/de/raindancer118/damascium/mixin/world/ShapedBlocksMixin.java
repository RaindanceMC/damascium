package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.BlockKinds;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Changes nothing. It makes {@link ForeignMixins} look at these classes, which only happens to those that Damascium has a mixin for. That
 * is how {@link BlockKinds} learns of other mods that change shapes.
 */
@Mixin({BlockBehaviour.class, Block.class, CrossCollisionBlock.class, FenceBlock.class, FenceGateBlock.class, WallBlock.class})
abstract class ShapedBlocksMixin {}
