package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.duel.mixin.FontAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * -Dduel.reload=3 loads all resources anew that many times (F3+T), every second time with another resource pack. Afterwards lists what
 * every block
 * state, every item and every letter looks like, so that two launches can be compared, and how much memory is still in use.
 */
final class Reload {
	static final int TIMES = Integer.getInteger("duel.reload", 0);
	private static final String PACK = "programmer_art";
	private static final List<Direction> SIDES = Arrays.asList(null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH,
			Direction.WEST, Direction.EAST);
	private static double seconds;
	/** Until the world is complete again and no loading screen hides it */
	private static String whole = "";

	private Reload() {}

	static void plan(Deque<Runnable> steps, Path out) {
		for (int time = 0; time <= TIMES; time++) {
			int number = time;
			var pack = time % 2 == 1 ? PACK : "vanilla";
			if (time > 0) {
				steps.add(() -> {
					Duel.await(() -> true);
					start(pack);
				});
				steps.add(() -> whole = Duel.awaited());
			}
			steps.add(() -> report(number + "-" + pack, out));
			steps.add(() -> Duel.seconds(1));
		}
	}

	private static void start(String pack) {
		var game = Minecraft.getInstance();
		var packs = game.getResourcePackRepository();
		var chosen = new ArrayList<>(packs.getSelectedIds());
		chosen.remove(PACK);
		if (pack.equals(PACK)) {
			chosen.add(PACK);
		}
		packs.setSelected(chosen);
		if (packs.getSelectedIds().contains(PACK) != pack.equals(PACK)) {
			throw new IllegalStateException("No resource pack " + PACK);
		}
		long start = System.nanoTime();
		game.reloadResourcePacks().thenRun(() -> seconds = (System.nanoTime() - start) / 1e9);
	}

	private static void report(String name, Path out) {
		var memory = Costs.memory(out.resolve("reload-" + name + "-heap.txt"));
		var looks = looks();
		try {
			Files.write(out.resolve("reload-" + name + ".txt"), looks);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
		System.out.printf("DUEL reload %s %.2f s, in the world again after %s %s, looks %08x%n", name, seconds, whole, memory,
				looks.hashCode());
	}

	private static List<String> looks() {
		var game = Minecraft.getInstance();
		var lines = new ArrayList<String>();
		var models = game.getModelManager();
		for (var block : BuiltInRegistries.BLOCK) {
			BlockState before = null;
			for (var state : block.getStateDefinition().getPossibleStates()) {
				lines.add(state + " " + look(game.getBlockRenderer().getBlockModel(state), state)
						+ (before != null && models.requiresRender(before, state)));
				before = state;
			}
		}
		for (var item : BuiltInRegistries.ITEM) {
			lines.add(item + " " + look(game.getItemRenderer().getModel(new ItemStack(item), null, null, 0), null));
		}
		var fonts = ((FontAccess.Manager) ((FontAccess.Game) game).getFontManager()).getFontSets();
		new TreeMap<>(fonts).forEach((name, font) -> new TreeMap<>(((FontAccess.OneFont) font).getGlyphsByWidth())
				.forEach((width, letters) -> lines.add("font " + name + " " + width + " wide: " + letters.size() + " "
						+ Arrays.hashCode(letters.intStream().sorted().toArray()))));
		for (int row = 0; row <= Character.MAX_CODE_POINT; row += 256) {
			var widths = new float[256];
			for (int i = 0; i < 256; i++) {
				widths[i] = game.font.getSplitter().stringWidth(Character.toString(row + i));
			}
			lines.add("letters from " + row + " " + Arrays.hashCode(widths));
		}
		return lines;
	}

	private static String look(BakedModel model, BlockState state) {
		int quads = 0, hash = 0;
		for (var side : SIDES) {
			for (int seed = 0; seed < 4; seed++) {
				var faces = model.getQuads(state, side, RandomSource.create(seed)).stream()
						.mapToInt(quad -> Arrays.deepHashCode(new Object[] {quad.getVertices(), quad.getTintIndex(),
							quad.getDirection().ordinal(), quad.isShade(), quad.getSprite().contents().name().toString()}))
						.toArray();
				if (state == null) {
					// Front and back of a flat item come out of a HashMap by side, whose order Java rolls anew for every launch
					Arrays.sort(faces);
				}
				quads += faces.length;
				hash = 31 * hash + Arrays.hashCode(faces);
			}
		}
		var hands = Arrays.stream(ItemDisplayContext.values()).map(model.getTransforms()::getTransform)
				.map(each -> each.rotation + " " + each.translation + " " + each.scale).toList();
		return String.format("%d quads %08x %b %b %b %b %s %08x ", quads, hash, model.useAmbientOcclusion(), model.isGui3d(),
				model.usesBlockLight(), model.isCustomRenderer(), model.getParticleIcon().contents().name(), hands.hashCode());
	}
}
