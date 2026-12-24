package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.world.RandomTickSections;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Which sections of a chunk have blocks with random ticks. */
@Mixin(value = RandomTickSections.class, remap = false)
abstract class RandomTickSectionsCheck {
	@Shadow
	@Final
	private LevelChunkSection[] sections;

	@Inject(method = "ticksRandomly", at = @At("RETURN"))
	private void duel$askTheSection(int section, CallbackInfoReturnable<Boolean> cir) {
		Checks.same("sections with random ticks", cir.getReturnValue() == sections[section].isRandomlyTicking(),
				() -> "section " + section);
	}
}
