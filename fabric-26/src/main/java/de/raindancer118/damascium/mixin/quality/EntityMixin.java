package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Item frames, paintings and armor stands can be switched off, and all entities can disappear at a shorter distance. */
@Mixin(Entity.class)
abstract class EntityMixin {
	/** Pretends that everything is farther away. Players are not, or whoever wants more speed would see them later than others do. */
	@ModifyArg(
			method = "shouldRender",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;shouldRenderAtSqrDistance(D)Z"))
	private double damascium$nearby(double distance) {
		var settings = Settings.get();
		if (!settings.itemFrames && (Object) this instanceof ItemFrame || !settings.paintings && (Object) this instanceof Painting
				|| !settings.armorStands && (Object) this instanceof ArmorStand) {
			return Double.POSITIVE_INFINITY;
		}
		int share = settings.nearbyThings;
		return share >= 100 || (Object) this instanceof Player ? distance : distance * 10000 / (share * share);
	}
}
