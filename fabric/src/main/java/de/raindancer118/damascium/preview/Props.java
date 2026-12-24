package de.raindancer118.damascium.preview;

import de.raindancer118.damascium.mixin.preview.BeaconBlockEntityAccessor;
import de.raindancer118.damascium.mixin.preview.ParticleEngineAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;

/** Animals, smoke and whatever else stands around in the {@link Scene}, so that each of the settings has something to show. */
final class Props {
	private static final int SMOKE_TICKS = 160;

	private final SceneLevel level;

	Props(SceneLevel level) {
		this.level = level;
		animal(EntityType.SHEEP, 19, -9, 130);
		animal(EntityType.SHEEP, 23, -11, 200);
		animal(EntityType.COW, 17, 9, 100);
		animal(EntityType.PIG, 16, 1, 250);
		animal(EntityType.CHICKEN, 15, -4, 20);
		animal(EntityType.CHICKEN, 17, -5, 100);
		animal(EntityType.CAT, 21, 0, 280);
		int y = Scene.HUT_Y + 1;
		var stand = new ArmorStand(level, Scene.HUT_X - 0.5, y, Scene.HUT_Z + 2.5);
		stand.setItemSlot(EquipmentSlot.HEAD, Items.IRON_HELMET.getDefaultInstance());
		stand.setItemSlot(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE.getDefaultInstance());
		stand.setItemSlot(EquipmentSlot.LEGS, Items.IRON_LEGGINGS.getDefaultInstance());
		stand.setItemSlot(EquipmentSlot.FEET, Items.IRON_BOOTS.getDefaultInstance());
		place(stand, 215);
		frame(new BlockPos(Scene.HUT_X + 2, y + 1, Scene.HUT_Z + 2), Direction.NORTH, Items.DIAMOND_PICKAXE);
		frame(new BlockPos(Scene.HUT_X - 2, y + 1, Scene.HUT_Z + 1), Direction.EAST, Items.COMPASS);
		var picture = level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT).getHolder(PaintingVariants.PLANT);
		picture.ifPresent(
				variant -> still(new Painting(level, new BlockPos(Scene.HUT_X - 2, y + 1, Scene.HUT_Z - 1), Direction.EAST, variant)));
	}

	private void animal(EntityType<? extends LivingEntity> type, double ahead, double right, float yaw) {
		int x = Scene.x(ahead, right);
		int z = Scene.z(ahead, right);
		var animal = type.create(level);
		if (animal != null) {
			animal.setPos(x + 0.5, level.scene.ground(x, z) + 1, z + 0.5);
			place(animal, yaw);
		}
	}

	private void place(LivingEntity entity, float yaw) {
		entity.setYRot(yaw);
		entity.yBodyRot = entity.yBodyRotO = entity.yHeadRot = entity.yHeadRotO = yaw;
		still(entity);
	}

	private void frame(BlockPos pos, Direction direction, Item item) {
		var frame = new ItemFrame(level, pos, direction);
		frame.setItem(item.getDefaultInstance(), false);
		still(frame);
	}

	private void still(Entity entity) {
		entity.setOldPosAndRot();
		// Otherwise the renderer takes it for one that has just appeared
		entity.tickCount = 1;
		level.add(entity);
	}

	/** Lets the fire burn for some seconds. */
	void live(Minecraft game, LocalPlayer player) {
		var engine = game.particleEngine;
		game.gameRenderer.getMainCamera().setup(level, player, false, false, 1);
		((ParticleEngineAccessor) engine).damascium$particles().clear();
		var random = level.getRandom();
		random.setSeed(118);
		if (!level.has(Scene.FIRE.getX() >> 4, Scene.FIRE.getZ() >> 4)) {
			return;
		}
		var fire = level.getBlockState(Scene.FIRE);
		for (int tick = 0; tick < SMOKE_TICKS; tick++) {
			if (random.nextFloat() < 0.11F) {
				CampfireBlock.makeParticles(level, Scene.FIRE, false, false);
			}
			for (int i = 0; i < 300; i++) {
				int x = Scene.FIRE.getX() + random.nextInt(24) - random.nextInt(24);
				int y = Scene.HUT_Y + 4 + random.nextInt(24) - random.nextInt(24);
				int z = Scene.FIRE.getZ() + random.nextInt(24) - random.nextInt(24);
				var pos = new BlockPos(x, y, z);
				var state = level.getBlockState(pos);
				if (!state.isAir()) {
					state.getBlock().animateTick(state, level, pos, random);
				}
			}
			fire.getBlock().animateTick(fire, level, Scene.FIRE, random);
			engine.tick();
		}
	}

	/** Its beam grows with time. What it may stand on is something only a server knows. */
	static void raise(BeaconBlockEntity beacon) {
		for (int i = 0; i < 40; i++) {
			BeaconBlockEntity.tick(beacon.getLevel(), beacon.getBlockPos(), beacon.getBlockState(), beacon);
		}
		((BeaconBlockEntityAccessor) beacon).damascium$levels(1);
	}
}
