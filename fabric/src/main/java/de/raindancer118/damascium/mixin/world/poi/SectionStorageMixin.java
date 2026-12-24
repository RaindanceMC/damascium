package de.raindancer118.damascium.mixin.world.poi;

import de.raindancer118.damascium.world.PoiColumns;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.Optional;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Marks the sections with points of interest in {@link PoiColumns} when a chunk is read and when a section gets its first content.
 */
@Mixin(SectionStorage.class)
abstract class SectionStorageMixin<R> implements PoiColumns.Holder {
	@Shadow
	@Final
	private Long2ObjectMap<Optional<R>> storage;
	@Shadow
	@Final
	protected LevelHeightAccessor levelHeightAccessor;
	@Unique
	private PoiColumns damascium$columns;

	@Override
	public PoiColumns damascium$columns() {
		if (damascium$columns == null) {
			damascium$columns = new PoiColumns(levelHeightAccessor.getMinSection(), levelHeightAccessor.getSectionsCount());
		}
		return damascium$columns;
	}

	@Inject(
			method = "readColumn(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/resources/RegistryOps;Lnet/minecraft/nbt/CompoundTag;)V",
			at = @At("RETURN"))
	private void damascium$markColumn(ChunkPos pos, RegistryOps<Tag> ops, CompoundTag tag, CallbackInfo ci) {
		var columns = damascium$columns();
		columns.markRead(pos.x, pos.z);
		for (int y = levelHeightAccessor.getMinSection(); y < levelHeightAccessor.getMaxSection(); y++) {
			long section = SectionPos.asLong(pos.x, y, pos.z);
			var content = storage.get(section);
			if (content != null && content.isPresent()) {
				columns.markSection(section);
			}
		}
	}

	@Inject(method = "getOrCreate", at = @At("RETURN"))
	private void damascium$markSection(long section, CallbackInfoReturnable<R> cir) {
		damascium$columns().markSection(section);
	}
}
