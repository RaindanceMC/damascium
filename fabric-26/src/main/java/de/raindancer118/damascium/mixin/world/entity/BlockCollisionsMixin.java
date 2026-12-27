package de.raindancer118.damascium.mixin.world.entity;

import de.raindancer118.damascium.world.CollisionSweep;
import java.util.function.BiFunction;
import net.minecraft.core.Cursor3D;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moves the cursor of Minecraft's search for collisions with {@link CollisionSweep}, which leaves out blocks that cannot collide.
 */
@Mixin(BlockCollisions.class)
abstract class BlockCollisionsMixin {
	@Shadow
	@Final
	private Cursor3D cursor;
	@Unique
	private CollisionSweep damascium$sweep;

	@Inject(
			method = "<init>(Lnet/minecraft/world/level/CollisionGetter;Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/phys/AABB;ZLjava/util/function/BiFunction;)V",
			at = @At("RETURN"))
	private void damascium$createSweep(CollisionGetter blocks, CollisionContext context, AABB box, boolean onlySuffocating,
			BiFunction<?, ?, ?> result, CallbackInfo ci) {
		damascium$sweep = new CollisionSweep(blocks, cursor, box);
	}

	@Redirect(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Cursor3D;advance()Z"))
	private boolean damascium$advance(Cursor3D cursor) {
		return damascium$sweep.advance();
	}
}
