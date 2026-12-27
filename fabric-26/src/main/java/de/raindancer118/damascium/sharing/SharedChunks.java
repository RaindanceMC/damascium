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
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * Lets the server of a singleplayer world use the same blocks and the same light in memory as the client, which has a copy of every chunk.
 * The render thread shares what it has just received, and the threads of the server that write there anyway take it over if it still equals
 * their own. Theorem 3 of docs/proof/sharing.md.
 */
public final class SharedChunks {
	/** The light of a section as it came in a packet. */
	private record LightSection(LightLayer layer, SectionPos pos, byte[] bytes) {}

	/** What the current packet has brought along. Only for the render thread. */
	private static List<LightSection> pendingLight = new ArrayList<>();

	private SharedChunks() {}

	/** For the render thread, as soon as it has received a chunk. */
	@SuppressWarnings("unchecked")
	public static void shareBlocks(MinecraftServer server, LevelChunk chunk) {
		var sections = chunk.getSections();
		var blocks = new PalettedContainer.Data[sections.length];
		for (int i = 0; i < sections.length; i++) {
			var states = sections[i].getStates();
			// Sections with a single kind of block hardly need any memory
			if (states.data.storage().getBits() > 0) {
				blocks[i] = ((SharedContainer<BlockState>) states).damascium$share();
			}
		}
		var dimension = chunk.getLevel().dimension();
		var pos = chunk.getPos();
		server.execute(() -> {
			var level = server.getLevel(dimension);
			var ofServer = level == null ? null : level.getChunkSource().getChunkNow(pos.x(), pos.z());
			if (ofServer != null && ofServer.getSectionsCount() == blocks.length) {
				adoptBlocks(ofServer, blocks);
			}
		});
	}

	/** @param blocks by section, null where there is nothing to share */
	@SuppressWarnings("unchecked")
	private static void adoptBlocks(LevelChunk chunk, PalettedContainer.Data<?>[] blocks) {
		for (int i = 0; i < blocks.length; i++) {
			if (blocks[i] != null) {
				adoptIfEqual(chunk.getSection(i).getStates(), (PalettedContainer.Data<BlockState>) blocks[i]);
			}
		}
	}

	/** Only for the thread that writes into the container. */
	@SuppressWarnings("unchecked")
	static <T> void adoptIfEqual(PalettedContainer<T> container, PalettedContainer.Data<T> shared) {
		if (container.data != shared && areEqual(container.data, shared)) {
			((SharedContainer<T>) container).damascium$adopt(shared);
		}
	}

	static <T> boolean areEqual(PalettedContainer.Data<T> a, PalettedContainer.Data<T> b) {
		return a.configuration().equals(b.configuration()) && a.storage().getClass() == b.storage().getClass()
				&& areEqual(a.palette(), b.palette()) && Arrays.equals(a.storage().getRaw(), b.storage().getRaw());
	}

	private static <T> boolean areEqual(Palette<T> a, Palette<T> b) {
		int size = a.getSize();
		if (a.getClass() != b.getClass() || size != b.getSize()) {
			return false;
		}
		// This one stands for all blocks of the game, in every container the same ones
		if (a instanceof GlobalPalette) {
			return true;
		}
		for (int i = 0; i < size; i++) {
			if (a.valueFor(i) != b.valueFor(i)) {
				return false;
			}
		}
		return true;
	}

	/** For the render thread, once for each section in a packet. {@link #shareLight} ends the packet. */
	public static void collectLight(LightLayer layer, SectionPos pos, byte[] bytes) {
		pendingLight.add(new LightSection(layer, pos, bytes));
	}

	/** @param server null if the server is not in this game */
	public static void shareLight(MinecraftServer server, ResourceKey<Level> dimension) {
		var sections = pendingLight;
		if (sections.isEmpty()) {
			return;
		}
		pendingLight = new ArrayList<>();
		var level = server == null ? null : server.getLevel(dimension);
		if (level == null) {
			return;
		}
		var engine = level.getChunkSource().getLightEngine();
		engine.consecutiveExecutor.schedule(() -> {
			for (var section : sections) {
				if (engine.getLayerListener(section.layer).getDataLayerData(section.pos) instanceof SharedLight ofServer) {
					ofServer.damascium$adoptIfEqual(section.bytes);
				}
			}
		});
	}
}
