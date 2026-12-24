package de.raindancer118.damascium.duel;

import com.mojang.authlib.GameProfile;
import de.raindancer118.damascium.duel.mixin.PlayerAccessor;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Players that only exist on this side of the connection. */
final class Guests {
	private Guests() {}

	/** Stands still. Minecraft goes on moving players even if time is frozen. */
	private static final class Guest extends RemotePlayer {
		Guest(ClientLevel level, GameProfile profile) {
			super(level, profile);
		}

		@Override
		public void tick() {
			tickCount = 0;
		}
	}

	static void sendHome(ClientLevel level) {
		level.players().stream().filter(Guest.class::isInstance).toList()
				.forEach(guest -> level.removeEntity(guest.getId(), Entity.RemovalReason.DISCARDED));
	}

	/** A full server: players in the game's own skins and in armour, only on this side of the connection. */
	static void invite(ClientLevel level, int x, int z) {
		for (int i = 0; i < 160; i++) {
			var guest = new Guest(level, new GameProfile(new UUID(118, i * 7919L), "Guest" + i));
			guest.setId(-1000 - i);
			guest.moveTo(x - 20 + i % 20 * 2, Stage.HEIGHT + 1, z - 20 + i / 20 * 2, i * 37 % 360, 0);
			guest.setYHeadRot(guest.getYRot());
			guest.setYBodyRot(guest.getYRot());
			guest.setOldPosAndRot();
			guest.getEntityData().set(PlayerAccessor.damascium$layers(), (byte) 127);
			guest.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i % 2 == 0 ? Items.DIAMOND_SWORD : Items.OAK_LOG));
			if (i % 3 == 0) {
				guest.setItemSlot(EquipmentSlot.CHEST, new ItemStack(i % 2 == 0 ? Items.IRON_CHESTPLATE : Items.ELYTRA));
				guest.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
			}
			level.addEntity(guest);
		}
	}
}
