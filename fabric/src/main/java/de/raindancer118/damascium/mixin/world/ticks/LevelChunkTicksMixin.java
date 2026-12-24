package de.raindancer118.damascium.mixin.world.ticks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.DueTicks;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills the set with the positions of all scheduled ticks only when somebody asks for it, see {@link DueTicks}. */
@Mixin(LevelChunkTicks.class)
abstract class LevelChunkTicksMixin<T> implements DueTicks.Source {
	@Shadow
	@Final
	private Queue<ScheduledTick<T>> tickQueue;
	@Shadow
	private List<SavedTick<T>> pendingTicks;
	@Shadow
	@Final
	@Mutable
	private Set<ScheduledTick<?>> ticksPerPosition;

	/** The set, its elements and adding them are all left out, until {@link #damascium$fillOnDemand} takes their place. */
	@WrapOperation(
			method = "<init>*",
			at = @At(
					value = "NEW",
					target = "(Lit/unimi/dsi/fastutil/Hash$Strategy;)Lit/unimi/dsi/fastutil/objects/ObjectOpenCustomHashSet;"))
	private ObjectOpenCustomHashSet<ScheduledTick<?>> damascium$skipSet(Hash.Strategy<ScheduledTick<?>> strategy,
			Operation<ObjectOpenCustomHashSet<ScheduledTick<?>>> original) {
		return null;
	}

	@WrapOperation(
			method = "<init>(Ljava/util/List;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/ticks/ScheduledTick;probe(Ljava/lang/Object;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/ticks/ScheduledTick;"))
	private ScheduledTick<T> damascium$skipProbe(T type, BlockPos pos, Operation<ScheduledTick<T>> original) {
		return null;
	}

	@WrapOperation(method = "<init>(Ljava/util/List;)V", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"))
	private boolean damascium$skipAdd(Set<ScheduledTick<?>> places, Object probe, Operation<Boolean> original) {
		return true;
	}

	@Inject(method = "<init>*", at = @At("RETURN"))
	private void damascium$fillOnDemand(CallbackInfo ci) {
		ticksPerPosition = new DueTicks(this);
	}

	@Override
	public void damascium$forEachTick(Consumer<ScheduledTick<?>> action) {
		if (pendingTicks != null) {
			pendingTicks.forEach(tick -> action.accept(ScheduledTick.probe(tick.type(), tick.pos())));
		}
		tickQueue.forEach(action);
	}
}
