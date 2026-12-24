package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Late, so it measures around what Damascium does here. */
@Mixin(value = TextureAtlas.class, priority = 2000)
abstract class TextureAtlasMixin {
	@Unique
	private static final boolean duel$COUNT = Boolean.getBoolean("duel.count");

	/** Water never shows the same frame in two launches. For comparing pictures it stands still. */
	@WrapMethod(method = "cycleAnimationFrames")
	private void duel$animated(Operation<Void> original) {
		if (duel$COUNT) {
			return;
		}
		long start = System.nanoTime();
		original.call();
		Duel.animated(System.nanoTime() - start);
	}
}
