package de.raindancer118.damascium.bench;

import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A mid-sized Create base: loaded belts, presses, a field of cogwheels, fans and turning sail contraptions. */
final class Factory {
	private static final int LINES = 16;
	private static final int LENGTH = 20;

	private final MinecraftServer server;
	private final ServerLevel level;
	private final BlockPos origin;

	private Factory(MinecraftServer server, BlockPos origin) {
		this.server = server;
		this.level = server.overworld();
		this.origin = origin;
	}

	static void build(MinecraftServer server, int x, int y, int z) {
		var factory = new Factory(server, new BlockPos(x, y, z));
		factory.fill(-3, 0, -4, 60, 0, 44, "minecraft:polished_andesite");
		factory.fill(-3, 1, -4, 60, 20, 44, "minecraft:air");
		factory.belts();
		factory.cogs();
		factory.windmills();
	}

	static void assemble(MinecraftServer server, int x, int y, int z) {
		var level = server.overworld();
		int running = 0;
		for (int i = 0; i < 8; i++) {
			BlockEntity entity = level.getBlockEntity(bearing(new BlockPos(x, y, z), i));
			if (entity instanceof MechanicalBearingBlockEntity bearing) {
				if (!bearing.isRunning()) {
					bearing.assemble();
				}
				running += bearing.isRunning() ? 1 : 0;
			}
		}
		System.out.println("BENCH contraptions running: " + running);
	}

	private static BlockPos bearing(BlockPos origin, int index) {
		return origin.offset(6 + (index % 4) * 13, 3, 38 - (index / 4) * 0).above((index / 4) * 5);
	}

	private void belts() {
		for (int line = 0; line < LINES; line++) {
			int z = line * 2;
			set(0, 1, z, "create:shaft[axis=z]");
			set(LENGTH, 1, z, "create:shaft[axis=z]");
			BeltConnectorItem.createBelts(level, origin.offset(0, 1, z), origin.offset(LENGTH, 1, z));
			set(-2, 2, z, "create:creative_crate{Filter:{id:\"minecraft:iron_ingot\",count:1}}");
			set(-1, 2, z, "create:andesite_funnel[facing=east,extracting=true]");
			set(LENGTH + 2, 1, z, "create:creative_crate");
			set(LENGTH + 1, 1, z, "create:andesite_funnel[facing=west,extracting=false]");
			set(LENGTH, 1, z + 1, "create:shaft[axis=z]");
			set(8, 3, z, "create:mechanical_press[facing=south]");
			set(8, 3, z + 1, "create:shaft[axis=z]");
			set(14, 1, z + 1, "create:encased_fan[facing=north]");
		}
		set(LENGTH, 1, -1, "create:creative_motor[facing=south]{ScrollValue:64}");
		set(8, 3, -1, "create:creative_motor[facing=south]{ScrollValue:64}");
	}

	private void cogs() {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				set(28 + x, 2, z, "create:cogwheel[axis=y]");
			}
		}
		set(28, 1, 0, "create:creative_motor[facing=up]{ScrollValue:32}");
		for (int i = 0; i < 8; i++) {
			set(28 + i * 2, 1, 20, "create:creative_motor[facing=south]{ScrollValue:64}");
			set(28 + i * 2, 1, 21, "create:encased_fan[facing=south]");
			set(28 + i * 2, 2, 24, "create:deployer[facing=south]");
			set(28 + i * 2, 2, 26, "create:depot");
		}
	}

	private void windmills() {
		for (int i = 0; i < 8; i++) {
			var at = bearing(origin, i).subtract(origin);
			set(at.getX(), at.getY() - 1, at.getZ(), "create:creative_motor[facing=up]{ScrollValue:16}");
			set(at.getX(), at.getY(), at.getZ(), "create:mechanical_bearing[facing=up]");
			fill(at.getX() - 4, at.getY() + 1, at.getZ() - 4, at.getX() + 4, at.getY() + 1, at.getZ() + 4, "create:white_sail[facing=up]");
		}
	}

	private void set(int x, int y, int z, String block) {
		run("setblock " + at(x, y, z) + " " + block);
	}

	private void fill(int x, int y, int z, int x2, int y2, int z2, String block) {
		run("fill " + at(x, y, z) + " " + at(x2, y2, z2) + " " + block);
	}

	private String at(int x, int y, int z) {
		return (origin.getX() + x) + " " + (origin.getY() + y) + " " + (origin.getZ() + z);
	}

	private void run(String command) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
	}
}
