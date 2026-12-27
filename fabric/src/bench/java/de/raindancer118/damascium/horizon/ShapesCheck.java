package de.raindancer118.damascium.horizon;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;

/** In which blocks a server sees something else than a player: {@code -Dduel.shapes=true}. */
public final class ShapesCheck {
	public static final boolean IS_WANTED = Boolean.getBoolean("duel.shapes");

	private ShapesCheck() {}

	public static void print() {
		var biomes = Minecraft.getInstance().level.registryAccess().registryOrThrow(Registries.BIOME);
		var player = new Substances(biomes, new float[] {1, 1, 1, 1, 1, 1}, true);
		var server = new BlockShapes();
		Map<String, TreeSet<String>> different = new TreeMap<>();
		int states = 0;
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			int number = Block.getId(state);
			var here = player.substance(number);
			var there = server.substance(number);
			if (here != there) {
				states++;
				different.computeIfAbsent(here + " but " + there, kind -> new TreeSet<>())
						.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
			}
		}
		System.out.println("DUEL shapes: %d of %d states differ %s".formatted(states, Block.BLOCK_STATE_REGISTRY.size(), different));
	}
}
