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
 * Looks for expired tickets only among those that can expire. Minecraft looks through the tickets of all chunks in every tick, and those of
 * players never expire. Theorem 31 of docs/proof/world.md.
 */
@Mixin(DistanceManager.class)
abstract class StaleTicketsMixin {
	@Unique
	private static final boolean damascium$ARE_TICKETS_UNCHANGED = !ForeignMixins.isIn(Ticket.class);
	@Shadow
	@Final
	Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> tickets;
	/** By chunk, the tickets of all chunks with one that may expire, and those of chunks that may have none at all. */
	@Unique
	private final Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> damascium$temporary = new Long2ObjectOpenHashMap<>();

	/** Whoever adds a ticket or looks for one gets here, and may leave an empty set behind. */
	@ModifyReturnValue(method = "getTickets", at = @At("RETURN"))
	private SortedArraySet<Ticket<?>> damascium$noteEmpty(SortedArraySet<Ticket<?>> ofChunk, long chunk) {
		if (ofChunk.isEmpty()) {
			damascium$temporary.put(chunk, ofChunk);
		}
		return ofChunk;
	}

	@Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)V", at = @At("TAIL"))
	private void damascium$noteTemporary(long chunk, Ticket<?> ticket, CallbackInfo ci) {
		if (ticket.getType().timeout() != 0) {
			damascium$temporary.put(chunk, tickets.get(chunk));
		}
	}

	@ModifyExpressionValue(
			method = "purgeStaleTickets",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/server/level/DistanceManager;tickets:Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;"))
	private Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> damascium$onlyTemporary(
			Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> all) {
		if (!damascium$ARE_TICKETS_UNCHANGED) {
			return all;
		}
		for (var entries = damascium$temporary.long2ObjectEntrySet().fastIterator(); entries.hasNext();) {
			var entry = entries.next();
			var ofChunk = entry.getValue();
			if (ofChunk.isEmpty()) {
				all.remove(entry.getLongKey(), ofChunk);
				entries.remove();
			} else if (ofChunk.stream().allMatch(ticket -> ticket.getType().timeout() == 0)) {
				entries.remove();
			}
		}
		return damascium$temporary;
	}

	/** Minecraft only removes the chunk from the map that it goes through, which is the one of the temporary tickets here. */
	@WrapOperation(
			method = "purgeStaleTickets",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectIterator;remove()V"))
	private void damascium$removeFromAll(ObjectIterator<?> entries, Operation<Void> remove,
			@Local Long2ObjectMap.Entry<SortedArraySet<Ticket<?>>> entry) {
		if (damascium$ARE_TICKETS_UNCHANGED) {
			tickets.remove(entry.getLongKey());
		}
		remove.call(entries);
	}
}
