package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Checks;
import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiSection;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;

/** Beds, bells and workplaces in a chunk. */
@Mixin(value = PoiManager.class, priority = 2000)
abstract class PoiManagerCheck extends SectionStorage<PoiSection> {
	private PoiManagerCheck() {
		super(null, null, null, null, null, null);
	}

	/** Around the whole method. An injection at its returns would not see those of the shortcut. */
	@WrapMethod(method = "getInChunk")
	private Stream<PoiRecord> duel$places(Predicate<Holder<PoiType>> type, ChunkPos pos, PoiManager.Occupancy occupancy,
			Operation<Stream<PoiRecord>> getInChunk) {
		var found = getInChunk.call(type, pos, occupancy).toList();
		var expected = new ArrayList<PoiRecord>();
		for (int y = levelHeightAccessor.getMinSection(); y < levelHeightAccessor.getMaxSection(); y++) {
			getOrLoad(SectionPos.asLong(pos.x, y, pos.z)).ifPresent(section -> section.getRecords(type, occupancy).forEach(expected::add));
		}
		Checks.same("places for villagers", expected.equals(found), () -> pos + " has " + expected.size() + " and not " + found.size());
		return found.stream();
	}
}
