package de.raindancer118.damascium.sharing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * Whoever plays alone has a server and a client in the same game, and both have every chunk. The server takes over what the client
 * has as well, on the threads that write there anyway. See docs/proof/sharing.md, theorem 3.
 */
public final class SharedChunks {
	private record Lit(LightLayer layer, SectionPos section, byte[] bytes) {
	}

	/** What the packet the render thread is working on brought along. */
	private static List<Lit> lit = new ArrayList<>();

	private SharedChunks() {
	}

	/** On the render thread, as soon as it has a new chunk. */
	@SuppressWarnings("unchecked")
	public static void blocks(MinecraftServer server, LevelChunk chunk) {
		var sections = chunk.getSections();
		var blocks = new PalettedContainer.Data[sections.length];
		for (int i = 0; i < sections.length; i++) {
			var states = sections[i].getStates();
			// The others hardly need any memory
			if (states.data.storage().getBits() > 0) {
				blocks[i] = ((SharedContainer<BlockState>) states).damascium$share();
			}
		}
		var dimension = chunk.getLevel().dimension();
		var pos = chunk.getPos();
		server.execute(() -> {
			var level = server.getLevel(dimension);
			var same = level == null ? null : level.getChunkSource().getChunkNow(pos.x, pos.z);
			for (int i = 0; same != null && same.getSectionsCount() == blocks.length && i < blocks.length; i++) {
				if (blocks[i] != null) {
					join(same.getSection(i).getStates(), (PalettedContainer.Data<BlockState>) blocks[i]);
				}
			}
		});
	}

	/** Only for the thread that writes into the container. */
	@SuppressWarnings("unchecked")
	static <T> void join(PalettedContainer<T> container, PalettedContainer.Data<T> noted) {
		if (container.data != noted && isSame(container.data, noted)) {
			((SharedContainer<T>) container).damascium$take(noted);
		}
	}

	static <T> boolean isSame(PalettedContainer.Data<T> one, PalettedContainer.Data<T> other) {
		var kinds = one.palette();
		var others = other.palette();
		int count = kinds.getSize();
		if (!one.configuration().equals(other.configuration()) || one.storage().getClass() != other.storage().getClass() || kinds.getClass() != others.getClass() || count != others.getSize()) {
			return false;
		}
		// That one is about all blocks there are
		for (int i = 0; i < count && !(kinds instanceof GlobalPalette); i++) {
			if (kinds.valueFor(i) != others.valueFor(i)) {
				return false;
			}
		}
		return Arrays.equals(one.storage().getRaw(), other.storage().getRaw());
	}

	/** On the render thread, for each layer in a packet. */
	public static void collect(LightLayer layer, SectionPos section, byte[] bytes) {
		lit.add(new Lit(layer, section, bytes));
	}

	/** @param server null if it is another game */
	public static void light(MinecraftServer server, ResourceKey<Level> dimension) {
		var all = lit;
		if (all.isEmpty()) {
			return;
		}
		lit = new ArrayList<>();
		var level = server == null ? null : server.getLevel(dimension);
		if (level != null) {
			var light = level.getChunkSource().getLightEngine();
			light.taskMailbox.tell(() -> {
				for (var one : all) {
					if (light.getLayerListener(one.layer).getDataLayerData(one.section) instanceof SharedLight same) {
						same.damascium$join(one.bytes);
					}
				}
			});
		}
	}
}
