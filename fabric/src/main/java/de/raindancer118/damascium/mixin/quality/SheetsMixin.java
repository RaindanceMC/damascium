package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.Sheets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Chests can look like presents all year or never. Minecraft wraps them only around Christmas. */
@Mixin(Sheets.class)
abstract class SheetsMixin {
	/** @param isChristmas as of the last time resources were loaded */
	@ModifyVariable(
			method = "chooseMaterial(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/level/block/state/properties/ChestType;Z)Lnet/minecraft/client/resources/model/Material;",
			at = @At("HEAD"),
			argsOnly = true)
	private static boolean damascium$presents(boolean isChristmas) {
		int wish = Settings.get().christmasChests;
		return wish == 0 ? isChristmas : wish == 1;
	}
}
