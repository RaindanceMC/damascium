package de.raindancer118.damascium.mixin.memory;

import com.google.common.collect.Table;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.memory.IndexedState;
import de.raindancer118.damascium.memory.StateTable;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lets each state find its neighbours in the {@link StateTable} of its block. */
@Mixin(StateHolder.class)
abstract class StateHolderMixin implements IndexedState {
	@Shadow
	@Final
	@Mutable
	private Reference2ObjectArrayMap<Property<?>, Comparable<?>> values;
	@Unique
	private StateTable damascium$states;
	@Unique
	private int damascium$index;

	@Override
	public Reference2ObjectArrayMap<Property<?>, Comparable<?>> damascium$values() {
		return values;
	}

	@Override
	public void damascium$setTable(StateTable states, int index) {
		damascium$states = states;
		damascium$index = index;
		values = states.shareProperties(values);
	}

	@WrapOperation(
			method = {"setValue", "trySetValue"},
			at = @At(
					value = "INVOKE",
					target = "Lcom/google/common/collect/Table;get(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object damascium$neighbour(Table<?, ?, ?> table, Object property, Object value, Operation<Object> original) {
		return damascium$states != null ? damascium$states.withValue(damascium$index, property, value)
				: original.call(table, property, value);
	}
}
