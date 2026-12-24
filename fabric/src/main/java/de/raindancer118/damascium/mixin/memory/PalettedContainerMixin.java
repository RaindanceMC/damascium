package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.memory.EmptyStorage;
import de.raindancer118.damascium.memory.OneAtATime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicIntegerFieldUpdater;
import net.minecraft.core.IdMap;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Removes from the lists of blocks and biomes what can be shared or is hardly ever needed, see {@link OneAtATime} and {@link EmptyStorage}.
 */
@Mixin(PalettedContainer.class)
abstract class PalettedContainerMixin implements OneAtATime.Guarded {
	@Unique
	private static final AtomicIntegerFieldUpdater<PalettedContainer> damascium$STATE = AtomicIntegerFieldUpdater
			.newUpdater(PalettedContainer.class, "damascium$state");
	/** Each of the dozen ways to store a section, only once. */
	@Unique
	private static final Map<Object, Object> damascium$CONFIGURATIONS = new ConcurrentHashMap<>();

	@Unique
	private volatile int damascium$state;
	@Mutable
	@Shadow
	@Final
	private ThreadingDetector threadingDetector;

	@WrapOperation(method = "<init>*", at = @At(value = "NEW", target = "net/minecraft/util/ThreadingDetector"))
	private ThreadingDetector damascium$onlyWhenNeeded(String name, Operation<ThreadingDetector> original) {
		return null;
	}

	@WrapMethod(method = "acquire")
	private void damascium$acquire(Operation<Void> original) {
		OneAtATime.acquire(this);
	}

	@WrapMethod(method = "release")
	private void damascium$release(Operation<Void> original) {
		OneAtATime.release(this);
	}

	@WrapOperation(
			method = {"createOrReuseData", "unpack"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/PalettedContainer$Strategy;getConfiguration(Lnet/minecraft/core/IdMap;I)Lnet/minecraft/world/level/chunk/PalettedContainer$Configuration;"))
	private static PalettedContainer.Configuration<?> damascium$share(PalettedContainer.Strategy strategy, IdMap<?> ids, int bits,
			Operation<PalettedContainer.Configuration<?>> original) {
		var configuration = original.call(strategy, ids, bits);
		var known = damascium$CONFIGURATIONS.putIfAbsent(configuration, configuration);
		return known == null ? configuration : (PalettedContainer.Configuration<?>) known;
	}

	@WrapOperation(method = "unpack", at = @At(value = "NEW", target = "net/minecraft/util/ZeroBitStorage"))
	private static ZeroBitStorage damascium$shareEmpty(int size, Operation<ZeroBitStorage> original) {
		return EmptyStorage.of(size);
	}

	@Override
	public int damascium$state() {
		return damascium$state;
	}

	@Override
	public boolean damascium$compareAndSetState(int expected, int next) {
		return damascium$STATE.compareAndSet((PalettedContainer) (Object) this, expected, next);
	}

	@Override
	public ThreadingDetector damascium$detector() {
		return threadingDetector;
	}

	@Override
	public void damascium$setDetector(ThreadingDetector detector) {
		threadingDetector = detector;
	}
}
