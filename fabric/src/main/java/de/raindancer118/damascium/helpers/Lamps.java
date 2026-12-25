package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * What gives light while it moves: torches in hands, burning mobs, dropped lanterns. The world itself keeps its light, only the picture
 * changes.
 */
public final class Lamps {
	/** As many as lamps.glsl takes. */
	public static final int MOST = 32;
	/** In blocks. Beyond that nobody sees the light of one. */
	private static final double REACH = 96;
	private static final int FULL = 15;

	/** Things that shine without being a block that does. */
	private static final Map<Item, Integer> SHINING = new IdentityHashMap<>(Map.ofEntries(
			Map.entry(Items.LAVA_BUCKET, 15), Map.entry(Items.NETHER_STAR, 12), Map.entry(Items.BLAZE_ROD, 10),
			Map.entry(Items.END_CRYSTAL, 10), Map.entry(Items.GLOW_BERRIES, 10), Map.entry(Items.BLAZE_POWDER, 8),
			Map.entry(Items.GLOWSTONE_DUST, 8), Map.entry(Items.FIRE_CHARGE, 8), Map.entry(Items.ENCHANTED_GOLDEN_APPLE, 4),
			Map.entry(Items.SPECTRAL_ARROW, 6), Map.entry(Items.MAGMA_CREAM, 5), Map.entry(Items.GLOW_INK_SAC, 5),
			Map.entry(Items.PRISMARINE_CRYSTALS, 5), Map.entry(Items.EXPERIENCE_BOTTLE, 4)));
	/** Goes out under water. */
	private static final Set<Item> FLAMES = Set.of(Items.TORCH, Items.SOUL_TORCH, Items.CAMPFIRE, Items.SOUL_CAMPFIRE, Items.JACK_O_LANTERN,
			Items.BLAZE_ROD, Items.BLAZE_POWDER, Items.FIRE_CHARGE);
	private static final Map<EntityType<?>, Integer> SHINING_ENTITIES = new IdentityHashMap<>(Map.ofEntries(
			Map.entry(EntityType.LIGHTNING_BOLT, 15), Map.entry(EntityType.FIREBALL, 14), Map.entry(EntityType.SMALL_FIREBALL, 12),
			Map.entry(EntityType.END_CRYSTAL, 12), Map.entry(EntityType.BLAZE, 10), Map.entry(EntityType.TNT, 10),
			Map.entry(EntityType.FIREWORK_ROCKET, 10), Map.entry(EntityType.DRAGON_FIREBALL, 10), Map.entry(EntityType.GLOW_SQUID, 8),
			Map.entry(EntityType.MAGMA_CUBE, 8), Map.entry(EntityType.WITHER_SKULL, 8), Map.entry(EntityType.SPECTRAL_ARROW, 8),
			Map.entry(EntityType.EYE_OF_ENDER, 7), Map.entry(EntityType.ALLAY, 5), Map.entry(EntityType.VEX, 5),
			Map.entry(EntityType.EXPERIENCE_ORB, 4)));

	private record Lamp(Entity carrier, int light, double distance) {}

	private static List<Lamp> lamps = List.of();
	/** Four numbers each: where from the camera, and how bright. */
	private static final float[] PLACES = new float[4 * MOST];
	private static int count;
	private static Vec3 camera = Vec3.ZERO;

	private Lamps() {}

	/** Once per tick: which of them are the closest. */
	public static void tick(ClientLevel level, Vec3 viewer) {
		int wanted = Settings.get().heldLight;
		if (wanted == 0) {
			clear();
			return;
		}
		var found = new ArrayList<Lamp>();
		Iterable<? extends Entity> all = wanted == 1 ? level.players() : level.entitiesForRendering();
		for (var entity : all) {
			double distance = entity.distanceToSqr(viewer);
			int light = distance < REACH * REACH && isSeen(entity) ? of(entity, wanted == 2) : 0;
			if (light > 0) {
				found.add(new Lamp(entity, light, distance));
			}
		}
		if (found.size() > MOST) {
			found.sort(Comparator.comparingDouble(Lamp::distance));
			found.subList(MOST, found.size()).clear();
		}
		lamps = found;
	}

	/** So that nothing keeps the last world. */
	public static void clear() {
		lamps = List.of();
		count = 0;
	}

	/** Before each picture. */
	public static void place(Vec3 from, float partialTick) {
		camera = from;
		count = 0;
		for (var lamp : lamps) {
			var carrier = lamp.carrier;
			if (carrier.isRemoved()) {
				continue;
			}
			int at = 4 * count++;
			PLACES[at] = (float) (Mth.lerp(partialTick, carrier.xo, carrier.getX()) - from.x);
			PLACES[at + 1] = (float) (Mth.lerp(partialTick, carrier.yo, carrier.getY()) + 0.7 * carrier.getBbHeight() - from.y);
			PLACES[at + 2] = (float) (Mth.lerp(partialTick, carrier.zo, carrier.getZ()) - from.z);
			PLACES[at + 3] = lamp.light;
		}
	}

	public static int count() {
		return count;
	}

	public static float[] places() {
		return PLACES;
	}

	/** Light must not give away who is invisible. The player's own lamp is no secret to the player. */
	private static boolean isSeen(Entity entity) {
		return !entity.isSpectator() && (!entity.isInvisible() || entity == Minecraft.getInstance().player);
	}

	/** @return how much light it gives, 0 to 15 */
	private static int of(Entity entity, boolean isAny) {
		boolean isInWater = entity.isUnderWater();
		int light = 0;
		if (isAny) {
			light = entity.isOnFire() && !isInWater ? FULL : SHINING_ENTITIES.getOrDefault(entity.getType(), 0);
			if (entity instanceof ItemEntity item) {
				light = Math.max(light, of(item.getItem(), isInWater));
			}
		}
		if (entity instanceof LivingEntity living && (isAny || entity instanceof Player)) {
			light = Math.max(light, Math.max(of(living.getMainHandItem(), isInWater), of(living.getOffhandItem(), isInWater)));
		}
		return light;
	}

	static int of(ItemStack stack, boolean isInWater) {
		if (stack.isEmpty()) {
			return 0;
		}
		var item = stack.getItem();
		if (isInWater && FLAMES.contains(item)) {
			return 0;
		}
		int shining = SHINING.getOrDefault(item, 0);
		return item instanceof BlockItem block ? Math.max(shining, block.getBlock().defaultBlockState().getLightEmission()) : shining;
	}

	/**
	 * @param packed the light of the world, as Minecraft packs it
	 * @return the same with that of the lamps
	 */
	public static int brighten(int packed, double x, double y, double z) {
		if (count == 0) {
			return packed;
		}
		float most = 0;
		for (int i = 0; i < 4 * count; i += 4) {
			double away = Mth.length(camera.x + PLACES[i] - x, camera.y + PLACES[i + 1] - y, camera.z + PLACES[i + 2] - z);
			most = Math.max(most, PLACES[i + 3] - (float) away);
		}
		int light = (int) most;
		return light > LightTexture.block(packed) ? LightTexture.pack(light, LightTexture.sky(packed)) : packed;
	}
}
