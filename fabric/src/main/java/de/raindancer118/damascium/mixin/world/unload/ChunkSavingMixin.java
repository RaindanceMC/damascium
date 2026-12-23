package de.raindancer118.damascium.mixin.world.unload;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.Pause;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ChunkSavingMixin {
	@Unique
	private final Pause damascium$pause = new Pause();

	@ModifyExpressionValue(method = "processUnloads", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"))
	private ObjectCollection<ChunkHolder> damascium$searchOrRest(ObjectCollection<ChunkHolder> chunks) {
		return damascium$pause.begin() ? chunks : ObjectSets.emptySet();
	}

	@Inject(method = "processUnloads", at = @At("RETURN"))
	private void damascium$searched(CallbackInfo ci, @Local ObjectIterator<ChunkHolder> chunks) {
		damascium$pause.end(!chunks.hasNext());
	}
}
