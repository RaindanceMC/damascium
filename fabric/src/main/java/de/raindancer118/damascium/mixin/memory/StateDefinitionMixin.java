package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import de.raindancer118.damascium.memory.Indexed;
import de.raindancer118.damascium.memory.States;
import java.util.Map;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StateDefinition.class)
abstract class StateDefinitionMixin {
	/** Called for every state in turn, in the order of the map. */
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/StateHolder;populateNeighbours(Ljava/util/Map;)V"))
	private void damascium$join(StateHolder<?, ?> state, Map<?, ?> all, Operation<Void> original, @Share("states") LocalRef<States> states, @Share("index") LocalIntRef index) {
		if (index.get() == 0) {
			states.set(States.of(all.values(), all.values().stream().map(each -> ((Indexed) each).damascium$values()).toList()));
		}
		if (states.get() == null) {
			index.set(index.get() + 1);
			original.call(state, all);
		} else {
			((Indexed) state).damascium$join(states.get(), index.get());
			index.set(index.get() + 1);
		}
	}
}
