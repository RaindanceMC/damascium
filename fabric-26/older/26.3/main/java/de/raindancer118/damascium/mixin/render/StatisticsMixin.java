package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What the debug screen says about the terrain. */
@Mixin(value = LevelExtractor.class, priority = 1100)
abstract class StatisticsMixin {
	@Inject(method = {"sectionStatistics", "getSectionStatistics"}, at = @At("HEAD"), cancellable = true)
	private void damascium$statistics(CallbackInfoReturnable<String> result) {
		if (Engine.current() != null) {
			var horizon = Horizon.current();
			var far = horizon == null ? "" : ", " + horizon.statistics();
			result.setReturnValue("Damascium: " + Engine.current().statistics() + far);
		}
	}
}
