package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Mobs in caves nobody can look into are not drawn. Names and outlines show through walls, so whoever has one is. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@WrapOperation(
			method = "shouldRender",
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean damascium$isReachable(Frustum frustum, AABB box, Operation<Boolean> isVisible, @Local(argsOnly = true) Entity entity) {
		if (!isVisible.call(frustum, box)) {
			return false;
		}
		var engine = Engine.current();
		return engine == null || !Settings.get().hiddenMobs || entity.shouldShowName()
				|| Minecraft.getInstance().shouldEntityAppearGlowing(entity)
				|| engine.mayShow(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
	}
}
