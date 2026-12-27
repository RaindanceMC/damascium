package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The height of the clouds can be chosen. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	/** Only worlds with clouds get here. */
	@WrapOperation(
			method = {"extract", "extractLevel"},
			at = @At(
					value = "FIELD",
					opcode = Opcodes.PUTFIELD,
					target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;cloudHeight:F"))
	private void damascium$cloudHeight(LevelRenderState state, float ofWorld, Operation<Void> set) {
		int height = Settings.get().cloudHeight;
		set.call(state, height == Settings.CLOUDS_OF_WORLD ? ofWorld : height);
	}
}
