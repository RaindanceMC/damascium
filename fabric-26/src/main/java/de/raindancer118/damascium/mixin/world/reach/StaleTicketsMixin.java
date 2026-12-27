package de.raindancer118.damascium.mixin.world.reach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ForeignMixins;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.List;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Looks for expired tickets only among those that can expire. Minecraft looks through the tickets of all chunks in every tick, and those of
 * players never expire. Theorem 31 of docs/proof/world.md.
 */
@Mixin(TicketStorage.class)
abstract class StaleTicketsMixin {
	@Unique
	private static final boolean damascium$ARE_TICKETS_UNCHANGED = !ForeignMixins.isIn(Ticket.class)
			&& !ForeignMixins.isIn(TicketType.class);
	@Shadow
	@Final
	private Long2ObjectOpenHashMap<List<Ticket>> tickets;
	/** The same lists as in {@link #tickets}, of all chunks with a ticket that may expire and maybe some more. */
	@Unique
	private final Long2ObjectOpenHashMap<List<Ticket>> damascium$temporary = new Long2ObjectOpenHashMap<>();
	/** Somebody else may remove tickets of any kind. */
	@Unique
	private boolean damascium$isPurging;

	@Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At("RETURN"))
	private void damascium$noteTemporary(long chunk, Ticket ticket, CallbackInfoReturnable<Boolean> result) {
		if (ticket.getType().hasTimeout()) {
			damascium$temporary.put(chunk, tickets.get(chunk));
		}
	}

	@WrapOperation(
			method = "purgeStaleTickets",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/TicketStorage;removeTicketIf(Lnet/minecraft/world/level/TicketStorage$TicketPredicate;Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;)V"))
	private void damascium$purge(TicketStorage self, TicketStorage.TicketPredicate isStale, Long2ObjectOpenHashMap<List<Ticket>> removed,
			Operation<Void> remove) {
		damascium$forgetOthers();
		damascium$isPurging = damascium$ARE_TICKETS_UNCHANGED;
		try {
			remove.call(self, isStale, removed);
		} finally {
			damascium$isPurging = false;
		}
	}

	@Unique
	private void damascium$forgetOthers() {
		for (var entries = damascium$temporary.long2ObjectEntrySet().fastIterator(); entries.hasNext();) {
			var entry = entries.next();
			var ofChunk = entry.getValue();
			if (tickets.get(entry.getLongKey()) != ofChunk || ofChunk.stream().noneMatch(ticket -> ticket.getType().hasTimeout())) {
				entries.remove();
			}
		}
	}

	@ModifyExpressionValue(
			method = "removeTicketIf",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/world/level/TicketStorage;tickets:Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;"))
	private Long2ObjectOpenHashMap<List<Ticket>> damascium$onlyTemporary(Long2ObjectOpenHashMap<List<Ticket>> all) {
		return damascium$isPurging ? damascium$temporary : all;
	}

	/** Minecraft only removes the chunk from the map that it goes through, which is the one of the temporary tickets here. */
	@WrapOperation(
			method = "removeTicketIf",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectIterator;remove()V"))
	private void damascium$removeFromAll(ObjectIterator<?> entries, Operation<Void> remove,
			@Local Long2ObjectMap.Entry<List<Ticket>> entry) {
		if (damascium$isPurging) {
			tickets.remove(entry.getLongKey());
		}
		remove.call(entries);
	}
}
