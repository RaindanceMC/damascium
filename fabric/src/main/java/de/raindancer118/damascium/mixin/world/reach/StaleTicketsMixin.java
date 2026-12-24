package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ForeignMixins;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.SortedArraySet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In every tick Minecraft looks through the tickets of all chunks for those that end on their own. Those of players never do. See
 * docs/proof/world.md, theorem 31.
 */
@Mixin(DistanceManager.class)
abstract class StaleTicketsMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS_TICKETS = !ForeignMixins.isIn(Ticket.class);
	@Shadow
	@Final
	Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> tickets;
	/** Where a ticket may end, or where there may be none at all. */
	@Unique
	private final Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> damascium$fleeting = new Long2ObjectOpenHashMap<>();

	/** Whoever wants to add one or to look for one gets here, and may leave an empty set behind. */
	@ModifyReturnValue(method = "getTickets", at = @At("RETURN"))
	private SortedArraySet<Ticket<?>> damascium$noteEmpty(SortedArraySet<Ticket<?>> here, long chunk) {
		if (here.isEmpty()) {
			damascium$fleeting.put(chunk, here);
		}
		return here;
	}

	@Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)V", at = @At("TAIL"))
	private void damascium$noteFleeting(long chunk, Ticket<?> ticket, CallbackInfo ci) {
		if (ticket.getType().timeout() != 0) {
			damascium$fleeting.put(chunk, tickets.get(chunk));
		}
	}

	@ModifyExpressionValue(
			method = "purgeStaleTickets",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/server/level/DistanceManager;tickets:Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;"))
	private Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> damascium$onlyFleeting(
			Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> all) {
		if (!damascium$MINECRAFTS_TICKETS) {
			return all;
		}
		for (var places = damascium$fleeting.long2ObjectEntrySet().fastIterator(); places.hasNext();) {
			var place = places.next();
			var here = place.getValue();
			if (here.isEmpty()) {
				all.remove(place.getLongKey(), here);
				places.remove();
			} else if (here.stream().allMatch(ticket -> ticket.getType().timeout() == 0)) {
				places.remove();
			}
		}
		return damascium$fleeting;
	}

	/** Minecraft only takes it out of the map that it goes through. */
	@WrapOperation(
			method = "purgeStaleTickets",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectIterator;remove()V"))
	private void damascium$removeFromAll(ObjectIterator<?> places, Operation<Void> remove,
			@Local Long2ObjectMap.Entry<SortedArraySet<Ticket<?>>> place) {
		if (damascium$MINECRAFTS_TICKETS) {
			tickets.remove(place.getLongKey());
		}
		remove.call(places);
	}
}
