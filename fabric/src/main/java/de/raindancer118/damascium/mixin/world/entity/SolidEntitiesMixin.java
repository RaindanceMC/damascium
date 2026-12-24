package de.raindancer118.damascium.mixin.world.entity;

import de.raindancer118.damascium.world.NearbyEntities;
import de.raindancer118.damascium.world.SolidEntities;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Does not search for collisions with other entities where none of them is solid, see {@link NearbyEntities}. Left out with NeoForge, where
 * other mods can add solid parts of entities that no section knows about.
 */
@Mixin(Level.class)
abstract class SolidEntitiesMixin implements LevelAccessor {
	/** How much {@code EntityGetter.getEntityCollisions} makes the box larger. */
	@Unique
	private static final double damascium$EPSILON = 1.0E-7;

	@Shadow
	protected abstract LevelEntityGetter<Entity> getEntities();

	/** Minecraft inherits this method from an interface. */
	@Override
	public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
		if ((entity == null || !SolidEntities.hasOwnRule(entity)) && getEntities() instanceof LevelEntityGetterAdapter<Entity> known
				&& !NearbyEntities.mayHaveSolids(known.sectionStorage.sections, box.inflate(damascium$EPSILON))) {
			return List.of();
		}
		return LevelAccessor.super.getEntityCollisions(entity, box);
	}
}
