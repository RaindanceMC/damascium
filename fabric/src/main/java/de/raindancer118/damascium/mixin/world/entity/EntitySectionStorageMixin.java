package de.raindancer118.damascium.mixin.world.entity;

import de.raindancer118.damascium.world.NearbyEntities;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Looks up the sections with entities around a box directly, see {@link NearbyEntities}. */
@Mixin(EntitySectionStorage.class)
abstract class EntitySectionStorageMixin<T extends EntityAccess> {
	@Shadow
	@Final
	private Long2ObjectMap<EntitySection<T>> sections;

	@Inject(method = "forEachAccessibleNonEmptySection", at = @At("HEAD"), cancellable = true)
	private void damascium$visit(AABB box, AbortableIterationConsumer<EntitySection<T>> visitor, CallbackInfo ci) {
		if (NearbyEntities.visit(sections, box, visitor)) {
			ci.cancel();
		}
	}
}
