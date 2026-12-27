package de.raindancer118.damascium.mixin.world.poi;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.world.PoiColumns;
import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;

/** Only asks the sections of a chunk that have points of interest, see {@link PoiColumns}. */
@Mixin(PoiManager.class)
abstract class PoiManagerMixin {
	@SuppressWarnings("unchecked")
	@WrapMethod(method = "getInChunk")
	private Stream<PoiRecord> damascium$skipEmptySections(Predicate<Holder<PoiType>> type, ChunkPos pos, PoiManager.Occupancy occupancy,
			Operation<Stream<PoiRecord>> original) {
		var storage = (SectionStorage<PoiSection, ?>) (Object) this;
		var sections = new ArrayList<PoiSection>(0);
		if (!((PoiColumns.Holder) this).damascium$columns().visit(pos.x(), pos.z(),
				section -> storage.getOrLoad(section).ifPresent(sections::add))) {
			return original.call(type, pos, occupancy);
		}
		return sections.isEmpty() ? Stream.empty() : sections.stream().flatMap(section -> section.getRecords(type, occupancy));
	}
}
