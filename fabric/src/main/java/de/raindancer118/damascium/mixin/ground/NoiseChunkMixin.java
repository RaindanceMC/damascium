package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ground.Blueprint;
import de.raindancer118.damascium.ground.GroundRules;
import de.raindancer118.damascium.ground.AquiferLevels;
import de.raindancer118.damascium.ground.ColumnCache;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseChunk.class)
abstract class NoiseChunkMixin implements GroundRules {
	@Shadow
	@Final
	private Aquifer aquifer;
	@Unique
	private NoiseRouter damascium$router;
	@Unique
	private Blueprint.Functions damascium$functions;
	@Unique
	private DensityFunction damascium$toggle;

	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
	private NoiseRouter damascium$build(NoiseRouter router, DensityFunction.Visitor visitor, Operation<NoiseRouter> original,
			@Local(argsOnly = true) RandomState world) {
		damascium$router = router;
		damascium$functions = Blueprint.build((NoiseChunk) (Object) this, world);
		if (damascium$functions == null) {
			damascium$functions = new Blueprint.Functions(original.call(router, visitor), null);
		}
		return damascium$functions.router();
	}

	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
	private DensityFunction damascium$buildDensity(DensityFunction density, DensityFunction.Visitor visitor,
			Operation<DensityFunction> original) {
		if (damascium$functions.density() == null) {
			damascium$functions = new Blueprint.Functions(damascium$functions.router(), original.call(density, visitor));
		}
		return damascium$functions.density();
	}

	@WrapOperation(
			method = "cachedClimateSampler",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
	private DensityFunction damascium$buildOnce(DensityFunction function, DensityFunction.Visitor visitor,
			Operation<DensityFunction> original) {
		var built = Blueprint.again(function, damascium$router, damascium$functions.router());
		return built == null ? original.call(function, visitor) : built;
	}

	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/OreVeinifier;create(Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;)Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;"))
	private NoiseChunk.BlockStateFiller damascium$keepToggle(DensityFunction toggle, DensityFunction ridged, DensityFunction gap,
			PositionalRandomFactory random, Operation<NoiseChunk.BlockStateFiller> original) {
		damascium$toggle = toggle;
		return original.call(toggle, ridged, gap, random);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$share(int cells, RandomState world, int x, int z, NoiseSettings heights,
			DensityFunctions.BeardifierOrMarker structures, NoiseGeneratorSettings settings, Aquifer.FluidPicker fluids, Blender blender,
			CallbackInfo ci) {
		if (aquifer instanceof AquiferLevels.User user) {
			user.damascium$use(AquiferLevels.of(world, settings, heights, fluids, blender));
		}
		Blueprint.keep((NoiseChunk) (Object) this, world, damascium$functions);
	}

	@ModifyReturnValue(method = "wrapNew", at = @At("RETURN"))
	private DensityFunction damascium$upwards(DensityFunction function) {
		return ColumnCache.of(function);
	}

	@Override
	public Blueprint.Functions damascium$functions() {
		return damascium$functions;
	}

	@Override
	public DensityFunction damascium$toggle() {
		return damascium$toggle;
	}
}
