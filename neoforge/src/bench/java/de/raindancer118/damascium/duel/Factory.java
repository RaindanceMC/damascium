package de.raindancer118.damascium.duel;

import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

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

	/** Blocks that are entities to Minecraft's renderer, once on a floor that will turn and once beside it. */
	static void buildCarousel(MinecraftServer server, int x, int y, int z) {
		var factory = new Factory(server, new BlockPos(x, y, z));
		factory.fill(-14, 0, -14, 14, 0, 14, "minecraft:polished_andesite");
		factory.fill(-14, 1, -14, 14, 14, 14, "minecraft:air");
		factory.set(0, 1, 0, "create:creative_motor[facing=up]{ScrollValue:16}");
		factory.set(0, 2, 0, "create:mechanical_bearing[facing=up]");
		factory.fill(-3, 3, -3, 3, 3, 3, "minecraft:slime_block");
		factory.furnish(-3, 4, -3);
		factory.furnish(6, 1, -3);
	}

	private void furnish(int x, int y, int z) {
		set(x, y, z, "minecraft:chest[facing=south,type=right]");
		set(x + 1, y, z, "minecraft:chest[facing=south,type=left]");
		set(x + 3, y, z, "minecraft:ender_chest[facing=south]");
		set(x + 5, y, z, "minecraft:red_shulker_box");
		set(x, y, z + 2, "minecraft:oak_sign[rotation=0]{front_text:{messages:['\"Damascium\"','\"and\"','\"Create\"','\"\"']}}");
		set(x + 2, y, z + 2, "minecraft:creeper_head[rotation=0]");
		set(x + 4, y, z + 2, "minecraft:decorated_pot");
		set(x + 6, y, z + 2, "minecraft:red_banner[rotation=0]");
		set(x, y, z + 5, "minecraft:blue_bed[facing=north,part=foot]");
		set(x, y, z + 4, "minecraft:blue_bed[facing=north,part=head]");
		set(x + 2, y, z + 4, "minecraft:enchanting_table");
		set(x + 4, y, z + 4, "minecraft:barrel[facing=up]");
		set(x + 6, y, z + 4, "minecraft:conduit[waterlogged=false]");
	}

	static void startCarousel(MinecraftServer server, int x, int y, int z) {
		System.out.println("DUEL contraptions running: " + assemble(server, new BlockPos(x, y + 2, z)));
	}

	static void assemble(MinecraftServer server, int x, int y, int z) {
		int running = 0;
		for (int i = 0; i < 8; i++) {
			running += assemble(server, bearing(new BlockPos(x, y, z), i));
		}
		System.out.println("DUEL contraptions running: " + running);
	}

	private static int assemble(MinecraftServer server, BlockPos at) {
		if (!(server.overworld().getBlockEntity(at) instanceof MechanicalBearingBlockEntity bearing)) {
			return 0;
		}
		if (!bearing.isRunning()) {
			bearing.assemble();
		}
		return bearing.isRunning() ? 1 : 0;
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
