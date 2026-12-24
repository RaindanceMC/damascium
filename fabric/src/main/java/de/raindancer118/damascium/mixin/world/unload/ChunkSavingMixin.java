package de.raindancer118.damascium.mixin.world.unload;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.IdleSaving;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectSets;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
abstract class ChunkSavingMixin implements IdleSaving.Saving {
	@Unique
	private static final boolean damascium$MINECRAFTS = !ForeignMixins.isChanged(ChunkMap.class, "damascium$searchLater");
	@Shadow
	@Final
	ServerLevel level;
	@Shadow
	private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;
	@Unique
	private final IdleSaving damascium$pause = new IdleSaving();

	@Shadow
	private boolean saveChunkIfNeeded(ChunkHolder chunk) {
		throw new AssertionError();
	}

	@ModifyExpressionValue(
			method = "processUnloads",
			at = @At(
					value = "INVOKE",
					target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"))
	private ObjectCollection<ChunkHolder> damascium$searchLater(ObjectCollection<ChunkHolder> chunks,
			@Local(argsOnly = true) BooleanSupplier hasTime) {
		if (!damascium$MINECRAFTS) {
			return chunks;
		}
		damascium$pause.tick(hasTime.getAsBoolean());
		return ObjectSets.emptySet();
	}

	/** Whoever has switched saving off in this tick copies the files of the world now. */
	@Override
	public void damascium$saveChanged(BooleanSupplier hasTime) {
		if (!level.noSave()) {
			damascium$pause.search(() -> visibleChunkMap.keySet().toLongArray(), name -> {
				var chunk = visibleChunkMap.get(name);
				return chunk != null && saveChunkIfNeeded(chunk);
			}, hasTime);
		}
	}
}
