package de.raindancer118.damascium.mixin.render;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.horizon.Horizon;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What the debug screen says about the terrain. */
@Mixin(value = LevelExtractor.class, priority = 1100)
abstract class StatisticsMixin {
	@Inject(method = "sectionStatistics", at = @At("HEAD"), cancellable = true)
	private void damascium$statistics(BiConsumer<String, Consumer<DebugFact>> facts, CallbackInfo ci) {
		if (Engine.current() != null) {
			var horizon = Horizon.current();
			var text = Engine.current().statistics() + (horizon == null ? "" : ", " + horizon.statistics());
			facts.accept("Damascium", fact -> fact.value(text));
			ci.cancel();
		}
	}
}
