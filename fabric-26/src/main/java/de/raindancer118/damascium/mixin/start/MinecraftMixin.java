package de.raindancer118.damascium.mixin.start;

import com.mojang.datafixers.DataFixer;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.memory.BlockCaches;
import de.raindancer118.damascium.memory.SturdyFaces;
import de.raindancer118.damascium.start.LazyDataFixer;
import de.raindancer118.damascium.start.OldWorlds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cleans up, and prepares for the worlds while the player is in the menus. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	@Final
	private LevelStorageSource levelSource;
	@Shadow
	@Final
	private DataFixer fixerUpper;
	@Shadow
	private boolean gameLoadFinished;
	@Shadow
	public ClientLevel level;

	/** Mods register their blocks while the game is being made, and none come later. */
	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$forgetShapes(CallbackInfo ci) {
		SturdyFaces.clear();
		BlockCaches.clear();
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void damascium$prepareForWorlds(CallbackInfo ci) {
		if (gameLoadFinished && level == null) {
			Engine.prepare();
		}
	}

	/** Once the title screen is there. */
	@Inject(method = "onGameLoadFinished", at = @At("HEAD"))
	private void damascium$prepareForOldWorlds(CallbackInfo ci) {
		if (fixerUpper instanceof LazyDataFixer late) {
			Thread.ofPlatform().name("Damascium old worlds").daemon().priority(Thread.MIN_PRIORITY).start(() -> {
				if (OldWorlds.hasOldWorld(levelSource)) {
					late.optimize(DataFixTypes.TYPES_FOR_LEVEL_LIST);
				}
			});
		}
	}
}
