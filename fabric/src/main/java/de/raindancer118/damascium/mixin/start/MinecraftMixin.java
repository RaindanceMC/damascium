package de.raindancer118.damascium.mixin.start;

import com.mojang.datafixers.DataFixer;
import de.raindancer118.damascium.platform.Leftovers;
import de.raindancer118.damascium.start.LazyDataFixer;
import de.raindancer118.damascium.start.OldWorlds;
import de.raindancer118.damascium.start.ProcessExit;
import net.minecraft.client.Minecraft;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cleans up and prepares for old worlds once the title screen is there, and keeps the game from hanging at its end. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	@Final
	private LevelStorageSource levelSource;
	@Shadow
	@Final
	private DataFixer fixerUpper;

	@Inject(method = "onGameLoadFinished", at = @At("HEAD"))
	private void damascium$afterTheStart(CallbackInfo ci) {
		Leftovers.forgetNames();
		if (fixerUpper instanceof LazyDataFixer late) {
			Thread.ofPlatform().name("Damascium old worlds").daemon().priority(Thread.MIN_PRIORITY).start(() -> {
				if (OldWorlds.hasOldWorld(levelSource)) {
					late.optimize(DataFixTypes.TYPES_FOR_LEVEL_LIST);
				}
			});
		}
	}

	@Inject(method = "destroy", at = @At(value = "INVOKE", target = "Ljava/lang/System;exit(I)V", remap = false))
	private void damascium$end(CallbackInfo ci) {
		ProcessExit.prepare();
	}
}
