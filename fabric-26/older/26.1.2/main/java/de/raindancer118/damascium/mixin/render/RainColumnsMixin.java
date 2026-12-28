package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.engine.Rain;
import de.raindancer118.damascium.world.RainBiomes;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves out the columns of rain and snow that are outside of the view (O9 of docs/proof/older.md). Other mods that change them come first.
 */
@Mixin(value = WeatherEffectRenderer.class, priority = 1100)
abstract class RainColumnsMixin {
	/** Whose columns are still to be looked at, null if that was done. */
	@Unique
	private Level damascium$level;
	@Unique
	private int damascium$ticks;
	@Unique
	private float damascium$partialTicks;
	/** Whether columns nobody can see may be left out. */
	@Unique
	private boolean damascium$knowsView;

	@Shadow
	public abstract void extractRenderState(Level level, int ticks, float partialTicks, Vec3 camera, WeatherRenderState state);

	/** Where the player really looks is only known when the picture is drawn, with the steps and what portals do to it. */
	@WrapMethod(method = "extractRenderState")
	private void damascium$later(Level level, int ticks, float partialTicks, Vec3 camera, WeatherRenderState state,
			Operation<Void> original) {
		boolean isLater = !damascium$knowsView && Rain.isOurs();
		damascium$level = isLater ? level : null;
		damascium$ticks = ticks;
		damascium$partialTicks = partialTicks;
		if (!isLater) {
			original.call(level, ticks, partialTicks, camera, state);
		}
	}

	@Inject(method = "render*", at = @At("HEAD"))
	private void damascium$look(CallbackInfo ci, @Local(argsOnly = true) Vec3 camera, @Local(argsOnly = true) WeatherRenderState state) {
		var level = damascium$level;
		if (level != null) {
			damascium$level = null;
			Rain.look();
			((RainBiomes.Holding) level).damascium$rainBiomes().lookAt(BlockPos.containing(camera).getY());
			damascium$knowsView = true;
			extractRenderState(level, damascium$ticks, damascium$partialTicks, camera, state);
			damascium$knowsView = false;
		}
	}

	@WrapOperation(
			method = "extractRenderState",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;getPrecipitationAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation damascium$inView(WeatherEffectRenderer self, Level level, BlockPos column,
			Operation<Biome.Precipitation> original,
			@Local(argsOnly = true) Vec3 camera, @Local(argsOnly = true) WeatherRenderState state) {
		return damascium$knowsView && !Rain.isInView(column.getX(), column.getZ(), camera, state.radius) ? Biome.Precipitation.NONE
				: original.call(self, level, column);
	}
}
