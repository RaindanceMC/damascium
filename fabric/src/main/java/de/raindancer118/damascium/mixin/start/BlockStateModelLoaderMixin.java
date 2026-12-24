package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ModelOven;
import de.raindancer118.damascium.start.StateModels;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loads the models of all block states on all cores, see {@link StateModels}. */
@Mixin(BlockStateModelLoader.class)
abstract class BlockStateModelLoaderMixin implements StateModels.Loader {
	@Shadow
	@Final
	private static Map<ResourceLocation, StateDefinition<Block, BlockState>> STATIC_DEFINITIONS;
	@Shadow
	@Final
	private Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> blockStateResources;
	@Shadow
	@Final
	private BlockColors blockColors;
	@Shadow
	@Final
	private BiConsumer<ModelResourceLocation, UnbakedModel> discoveredModelOutput;
	@Shadow
	@Final
	private Object2IntMap<BlockState> modelGroups;
	@Shadow
	private int nextModelGroup;
	@Unique
	private UnbakedModel damascium$missing;

	@Shadow
	private void loadBlockStateDefinitions(ResourceLocation id, StateDefinition<Block, BlockState> definition) {
		throw new AssertionError();
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$keepMissing(Map<?, ?> resources, ProfilerFiller profiler, UnbakedModel missing, BlockColors colors,
			BiConsumer<?, ?> output, CallbackInfo ci) {
		damascium$missing = missing;
	}

	@Inject(method = "loadAllBlockStates", at = @At("HEAD"), cancellable = true)
	private void damascium$onAllCores(CallbackInfo ci) {
		if (ModelOven.isSafe()) {
			ci.cancel();
			nextModelGroup = StateModels.load(STATIC_DEFINITIONS,
					output -> new BlockStateModelLoader(blockStateResources, InactiveProfiler.INSTANCE, damascium$missing, blockColors,
							output),
					discoveredModelOutput, modelGroups, nextModelGroup);
		}
	}

	@Override
	public void damascium$load(ResourceLocation id, StateDefinition<Block, BlockState> definition) {
		loadBlockStateDefinitions(id, definition);
	}

	@Override
	public Object2IntMap<BlockState> damascium$groups() {
		return modelGroups;
	}

	@Override
	public int damascium$nextGroup() {
		return nextModelGroup;
	}
}
