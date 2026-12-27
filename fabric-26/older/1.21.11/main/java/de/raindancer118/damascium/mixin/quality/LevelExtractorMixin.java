package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The height of the clouds can be chosen. There is no {@code LevelExtractor} yet, the renderer still asks the world itself. */
@Mixin(LevelRenderer.class)
abstract class LevelExtractorMixin {
	/** Only worlds with clouds get here. NeoForge has two methods of that name. */
	@ModifyVariable(method = "addCloudsPass*", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private float damascium$cloudHeight(float ofWorld) {
		int height = Settings.get().cloudHeight;
		return height == Settings.CLOUDS_OF_WORLD ? ofWorld : height;
	}
}
