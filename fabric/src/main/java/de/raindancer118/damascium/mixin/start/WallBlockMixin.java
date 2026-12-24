package de.raindancer118.damascium.mixin.start;

import com.google.common.collect.ImmutableMap;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Computes the shapes of walls only once. All 25 walls have the same ones, which follow from six sizes and the values of the state, but
 * Minecraft joins them anew for each wall. The idea is ModernFix' (LGPL-3.0). Theorem 7 of docs/proof/start.md.
 */
@Mixin(WallBlock.class)
abstract class WallBlockMixin extends Block {
	/** By the sizes and the properties, in the order of the states. */
	@Unique
	private static final Map<List<Object>, List<VoxelShape>> damascium$known = new ConcurrentHashMap<>();

	private WallBlockMixin(Properties properties) {
		super(properties);
	}

	@WrapMethod(method = "makeShapes")
	private Map<BlockState, VoxelShape> damascium$share(float post, float side, float postHeight, float bottom, float low, float tall,
			Operation<Map<BlockState, VoxelShape>> original) {
		var states = stateDefinition.getPossibleStates();
		var key = List.<Object>of(post, side, postHeight, bottom, low, tall, List.copyOf(stateDefinition.getProperties()));
		var known = damascium$known.get(key);
		if (known == null) {
			var shapes = original.call(post, side, postHeight, bottom, low, tall);
			// A wall of another mod may have states without a shape
			if (shapes.size() == states.size()) {
				damascium$known.put(key, states.stream().map(shapes::get).toList());
			}
			return shapes;
		}
		var shapes = ImmutableMap.<BlockState, VoxelShape>builderWithExpectedSize(states.size());
		for (int i = 0; i < states.size(); i++) {
			shapes.put(states.get(i), known.get(i));
		}
		return shapes.build();
	}
}
