package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.CalmDebug;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The debug screen (F3) can keep its lines for a quarter of a second. Collecting them in every frame costs more than drawing them, and
 * nobody can read numbers that change faster.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugScreenOverlayMixin {
	@Unique
	private final CalmDebug damascium$calm = new CalmDebug();

	@WrapOperation(
			method = {"extractRenderState", "render"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
	private void damascium$sometimes(DebugScreenEntry entry, DebugScreenDisplayer into, Level level, LevelChunk client, LevelChunk server,
			Operation<Void> display) {
		if (Settings.get().calmDebug) {
			damascium$calm.show(entry, into, System.nanoTime(), notes -> display.call(entry, notes, level, client, server));
		} else {
			display.call(entry, into, level, client, server);
		}
	}
}
