package de.raindancer118.damascium.mixin.world.entity;

import de.raindancer118.damascium.world.BlockColliders;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Level.class)
abstract class LevelMixin implements LevelAccessor {
	@Override
	public Optional<BlockPos> findSupportingBlock(Entity entity, AABB box) {
		return BlockColliders.supporting(this, entity, box);
	}
}
