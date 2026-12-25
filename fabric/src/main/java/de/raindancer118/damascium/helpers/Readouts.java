package de.raindancer118.damascium.helpers;

import com.google.common.collect.Ordering;
import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.Team;

/** What the interface can say about things in addition to Minecraft: their names, how much longer they last, what was picked up. */
public final class Readouts {
	private static final int SHADE_COLOR = 0x90000000;
	private static final int TEXT_COLOR = 0xFFFFFFFF;
	private static final int QUIET_COLOR = 0xFFB4B4B4;
	/** Less than a tenth is left. */
	private static final int LOW_COLOR = 0xFFFF6A50;
	private static final int ICON = 16;
	private static final int ROW = 18;
	private static final int MARGIN = 4;
	private static final int BOSS_BAR = 19;
	private static final int HALF_HOTBAR = 91;
	/** Right of the hotbar there can be the other hand or, for right-handed players, how strong the next hit is. */
	private static final int BESIDE_HOTBAR = 29;
	private static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
		EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final int TICKS_PER_SECOND = 20;

	private static final Pickups PICKUPS = new Pickups();

	private Readouts() {}

	public static void draw(GuiGraphics graphics) {
		var game = Minecraft.getInstance();
		if (game.options.hideGui || game.player == null || game.getDebugOverlay().showDebugScreen()) {
			return;
		}
		var settings = Settings.get();
		if (settings.lookedAt) {
			drawLookedAt(graphics, game);
		}
		if (settings.gearState) {
			drawGear(graphics, game);
		}
		if (settings.effectTimes) {
			drawEffects(graphics, game);
		}
		if (settings.pickedUp) {
			drawPickups(graphics, game);
		}
	}

	/** Somebody has put this into his pockets. */
	public static void pickedUp(LivingEntity who, ItemStack stack, int count) {
		if (Settings.get().pickedUp && who == Minecraft.getInstance().player && count > 0) {
			PICKUPS.add(stack, count, System.nanoTime());
		}
	}

	private static void drawLookedAt(GuiGraphics graphics, Minecraft game) {
		var hit = game.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS || game.player.isSpectator()) {
			return;
		}
		int y = MARGIN + BOSS_BAR * game.gui.getBossOverlay().events.size();
		if (hit instanceof BlockHitResult block) {
			var state = asSeen(game.level.getBlockState(block.getBlockPos()));
			if (state.isAir()) {
				return;
			}
			var item = state.getBlock().getCloneItemStack(game.level, block.getBlockPos(), state);
			sign(graphics, game, y, item, state.getBlock().getName(), BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
		} else if (hit instanceof EntityHitResult entityHit && mayKnow(game.player, entityHit.getEntity())) {
			var entity = entityHit.getEntity();
			sign(graphics, game, y, ItemStack.EMPTY, named(entity), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
		}
	}

	/** Silverfish hide in blocks that look like others. */
	static BlockState asSeen(BlockState state) {
		return state.getBlock() instanceof InfestedBlock infested ? infested.hostStateByInfested(state) : state;
	}

	/** Whoever hides must not be found with it. */
	private static boolean mayKnow(Player player, Entity entity) {
		return !entity.isInvisibleTo(player) && (!(entity instanceof Player) || showsName(entity.getTeam(), player.getTeam()));
	}

	/**
	 * For another player, like the name above the head. Minecraft does not care about {@code viewers} either if there is none.
	 *
	 * @param team of the other player, or null
	 * @param viewers team of who looks, or null
	 */
	static boolean showsName(Team team, Team viewers) {
		return team == null || switch (team.getNameTagVisibility()) {
			case ALWAYS -> true;
			case NEVER -> false;
			case HIDE_FOR_OTHER_TEAMS -> viewers == null || team.isAlliedTo(viewers);
			case HIDE_FOR_OWN_TEAM -> viewers == null || !team.isAlliedTo(viewers);
		};
	}

	/** Other players keep their health for themselves. */
	private static Component named(Entity entity) {
		var name = entity.getDisplayName().copy();
		if (entity instanceof LivingEntity living && !(entity instanceof Player)) {
			name.append("  " + number(living.getHealth() / 2) + " / " + number(living.getMaxHealth() / 2) + " ❤");
		}
		return name;
	}

	/** One digit behind the point, unless that is a zero. */
	static String number(float value) {
		float rounded = Math.round(value * 10) / 10F;
		return rounded == (int) rounded ? String.valueOf((int) rounded) : String.format(Locale.ROOT, "%.1f", rounded);
	}

	/** @param source who has made it, only said if that is not Minecraft */
	private static void sign(GuiGraphics graphics, Minecraft game, int y, ItemStack item, Component name, String source) {
		boolean isForeign = !source.equals("minecraft");
		int icon = item.isEmpty() ? 0 : ICON + 5;
		int width = icon + Math.max(game.font.width(name), isForeign ? game.font.width(source) : 0);
		int height = isForeign || icon > 0 ? 20 : 11;
		int x = (graphics.guiWidth() - width) / 2;
		graphics.fill(x - 4, y - 2, x + width + 4, y + height, SHADE_COLOR);
		if (icon > 0) {
			graphics.renderItem(item, x, y + 1);
		}
		int textY = isForeign || icon == 0 ? y : y + 5;
		graphics.drawString(game.font, name, x + icon, textY, TEXT_COLOR, false);
		if (isForeign) {
			graphics.drawString(game.font, source, x + icon, y + 10, QUIET_COLOR, false);
		}
	}

	/** Next to the hotbar: what is worn and held, and how often it can still be used. */
	private static void drawGear(GuiGraphics graphics, Minecraft game) {
		var worn = new ArrayList<ItemStack>();
		for (var slot : GEAR) {
			var item = game.player.getItemBySlot(slot);
			if (item.isDamageableItem()) {
				worn.add(item);
			}
		}
		boolean isTaken = game.options.mainHand().get() == HumanoidArm.LEFT
				|| game.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR;
		int x = graphics.guiWidth() / 2 + HALF_HOTBAR + 6 + (isTaken ? BESIDE_HOTBAR : 0);
		int y = graphics.guiHeight() - ROW * worn.size() - 1;
		for (var item : worn) {
			int left = item.getMaxDamage() - item.getDamageValue();
			graphics.renderItem(item, x, y);
			graphics.drawString(game.font, String.valueOf(left), x + ICON + 3, y + 5,
					left * 10 < item.getMaxDamage() ? LOW_COLOR : TEXT_COLOR);
			y += ROW;
		}
	}

	/** Below the pictures that Minecraft draws, in the same order. */
	private static void drawEffects(GuiGraphics graphics, Minecraft game) {
		if (game.screen instanceof EffectRenderingInventoryScreen inventory && inventory.canSeeEffects()) {
			// There are none then, the inventory has its own list
			return;
		}
		int good = 0;
		int bad = 0;
		for (var effect : Ordering.natural().reverse().sortedCopy(game.player.getActiveEffects())) {
			if (!effect.showIcon()) {
				continue;
			}
			boolean isGood = effect.getEffect().value().isBeneficial();
			int column = isGood ? ++good : ++bad;
			int x = graphics.guiWidth() - 25 * column + 12;
			int y = (game.isDemo() ? 16 : 1) + (isGood ? 0 : 26) + 16;
			var text = time(effect);
			graphics.pose().pushPose();
			graphics.pose().translate(x, y, 0);
			graphics.pose().scale(0.75F, 0.75F, 1);
			graphics.drawString(game.font, text, -game.font.width(text) / 2, 0, TEXT_COLOR);
			graphics.pose().popPose();
		}
	}

	private static String time(MobEffectInstance effect) {
		return effect.isInfiniteDuration() ? "∞" : time(effect.getDuration() / TICKS_PER_SECOND);
	}

	/** "0:07", "12:30" or "2 h". */
	static String time(int seconds) {
		return seconds >= 3600 ? seconds / 3600 + " h" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}

	private static void drawPickups(GuiGraphics graphics, Minecraft game) {
		long now = System.nanoTime();
		List<Pickups.Pickup> all = PICKUPS.visible(now);
		int y = graphics.guiHeight() - MARGIN - ROW;
		for (var pickup : all) {
			int alpha = (int) (255 * pickup.strength(now));
			// Text with less than this is drawn as if it was opaque
			if (alpha < 8) {
				continue;
			}
			var text = Component.literal(pickup.count + " × ").append(pickup.item.getHoverName());
			int x = graphics.guiWidth() - MARGIN - ICON;
			graphics.renderItem(pickup.item, x, y);
			graphics.drawString(game.font, text, x - 4 - game.font.width(text), y + 5, alpha << 24 | TEXT_COLOR & 0xFFFFFF);
			y -= ROW;
		}
	}
}
