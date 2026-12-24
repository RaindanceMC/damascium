package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import de.raindancer118.damascium.start.LazyDataFixer;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.SharedConstants;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Puts a {@link LazyDataFixer} in place of Minecraft's, so that nothing is built or prepared until something old turns up. */
@Mixin(DataFixers.class)
abstract class DataFixersMixin {
	@Unique
	private static LazyDataFixer damascium$fixer;

	@WrapOperation(
			method = "<clinit>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/datafix/DataFixers;createFixerUpper()Lcom/mojang/datafixers/DataFixerBuilder$Result;"))
	private static DataFixerBuilder.Result damascium$later(Operation<DataFixerBuilder.Result> original) {
		// Only warns in the log about entities that no data fixer knows, and would need it for that
		SharedConstants.CHECK_DATA_FIXER_SCHEMA = false;
		damascium$fixer = new LazyDataFixer(() -> original.call());
		return null;
	}

	@WrapMethod(method = "getDataFixer")
	private static DataFixer damascium$lateFixer(Operation<DataFixer> original) {
		return damascium$fixer;
	}

	/** Called at the start. {@link LazyDataFixer#optimize} makes up for it if there is an old world. */
	@WrapMethod(method = "optimize")
	private static CompletableFuture<?> damascium$notYet(Set<TypeReference> types, Operation<CompletableFuture<?>> original) {
		return CompletableFuture.completedFuture(null);
	}
}
