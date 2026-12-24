package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.lwjgl.system.MemoryUtil;

/**
 * Collects what entities and block entities draw and draws it by type. Minecraft draws right away whenever the type changes,
 * so with mixed animals every one of them is a draw call of its own.
 */
public final class Batches {
	/** Off only to compare. */
	public static boolean on = true;
	/** While a shader pack draws: its programs want finished vertices, and it decides itself what blends. */
	public static boolean plain;
	private static final int START_SIZE = 64 * 1024;
	/** Types with moving textures are new ones in every frame, so nothing may remember all of them. */
	static final int KNOWN_TYPES = 2048;

	/**
	 * What the types are to the order.
	 *
	 * @param patterns what the order knows them as when they lie on something solid. null if the type could not
	 */
	private record Kind(boolean blends, CutoutConsumer choosing, Object patterns) {}

	/** One buffer, and what was drawn to it. */
	private record Batch(RenderType type, boolean solid, BufferBuilder builder, ByteBufferBuilder room) {
		PartSink parts() {
			return (PartSink) builder;
		}
	}

	private final DrawOrder<Object> order = new DrawOrder<>();
	private final List<Batch> batches = new ArrayList<>();
	private final List<ByteBufferBuilder> memory = new ArrayList<>();
	private final Map<RenderType, Kind> kinds = new IdentityHashMap<>();
	/** The last one picked, and as what. Most parts go where the one before went. */
	private Object last;
	private Batch batch;
	private int thing;
	/** While a banner draws, whose patterns lie on its cloth: docs/PROOF.md, lemma 20. */
	private boolean onCloth;
	/** Grows whenever everything was drawn. */
	private int round = 1;

	/** From now on another entity or block entity draws. */
	public void next() {
		order.next();
		thing++;
		last = null;
	}

	/** Everything on tape is of the other kind then, or belongs to another pack. */
	public static void plain(boolean isPlain) {
		if (plain != isPlain) {
			plain = isPlain;
			StaticBlockEntities.forget();
		}
	}

	int round() {
		return round;
	}

	int knownTypes() {
		return kinds.size();
	}

	private Kind kind(RenderType type) {
		return kinds.computeIfAbsent(type, known -> new Kind(blends(known),
				CutoutConsumer.couldBeSolid(known) ? new CutoutConsumer(this, known) : null, isPattern(known) ? new Object() : null));
	}

	/** @see Batching#damascium$sink */
	public PartSink sink(RenderType type, boolean solid) {
		var kind = kind(type);
		if (!solid) {
			return pick(type, type, kind.blends).parts();
		}
		if (kind.patterns != null) {
			return pick(type, kind.patterns, false).parts();
		}
		return chooses(kind) ? pick(type, kind.choosing.solid, false).parts() : null;
	}

	void onCloth(boolean isOnCloth) {
		onCloth = isOnCloth;
	}

	/** @return everything since the last time instead of drawing it. null if it cannot be repeated */
	Recording.Strip[] takeAll() {
		var strips = new Recording.Strip[batches.size()];
		boolean repeatable = true;
		try {
			for (int i = 0; i < strips.length; i++) {
				var batch = batches.get(i);
				var parts = plain ? null : batch.parts().damascium$giveParts();
				int[] vertices = {};
				int count = 0;
				try (var mesh = batch.builder.build()) {
					if (mesh != null) {
						var mode = mesh.drawState().mode();
						repeatable &= mode == VertexFormat.Mode.QUADS || mode == VertexFormat.Mode.TRIANGLES;
						count = mesh.drawState().vertexCount();
						vertices = PartBatch.copy(MemoryUtil.memAddress(mesh.vertexBuffer()),
								count * mesh.drawState().format().getVertexSize() / 4);
					}
				}
				strips[i] = new Recording.Strip(batch.type, batch.solid, parts == null ? new int[0] : parts.copyParts(),
						parts == null ? new int[0] : parts.copyFaces(), vertices, count);
				if (parts != null) {
					parts.putBack();
				}
			}
		} finally {
			clear();
		}
		return repeatable ? strips : null;
	}

	public VertexConsumer get(RenderType type) {
		var kind = kind(type);
		if (onCloth && kind.patterns != null) {
			return pick(type, kind.patterns, false).builder;
		}
		return chooses(kind) ? kind.choosing : pick(type, type, kind.blends).builder;
	}

	private static boolean chooses(Kind kind) {
		return !plain && kind.choosing != null && kind.choosing.begin();
	}

	/** Where the vertices of a type go that blends. */
	BufferBuilder blended(RenderType type) {
		return pick(type, type, true).builder;
	}

	/**
	 * Where its opaque parts go.
	 * @param key what the order knows them as
	 */
	PartSink solid(RenderType type, Object key) {
		return (last == key ? batch : pick(type, key, false)).parts();
	}

	private Batch pick(RenderType type, Object key, boolean blends) {
		int at = order.pick(key, blends, type.canConsolidateConsecutiveGeometry());
		if (order.isNew()) {
			if (batches.size() == memory.size()) {
				memory.add(new ByteBufferBuilder(START_SIZE));
			}
			var room = memory.get(batches.size());
			var made = new Batch(type, key != type, new BufferBuilder(room, type.mode(), type.format()), room);
			if (!plain) {
				made.parts().damascium$accept(type, blends, key != type);
			}
			batches.add(at, made);
		}
		last = key;
		batch = batches.get(at);
		batch.parts().damascium$enter(thing);
		return batch;
	}

	/** Anything but a solid surface that depth sorts out on its own. */
	private static boolean blends(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType known)) {
			return true;
		}
		var state = known.state();
		return state.transparencyState != RenderStateShard.NO_TRANSPARENCY || state.depthTestState != RenderStateShard.LEQUAL_DEPTH_TEST
				|| state.writeMaskState != RenderStateShard.COLOR_DEPTH_WRITE || state.colorLogicState != RenderStateShard.NO_COLOR_LOGIC
				|| known.sortOnUpload();
	}

	/** Colours what is there and leaves the depth alone. */
	private static boolean isPattern(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType known) || type.format() != DefaultVertexFormat.NEW_ENTITY) {
			return false;
		}
		var state = known.state();
		return state.transparencyState == RenderStateShard.TRANSLUCENT_TRANSPARENCY
				&& state.depthTestState == RenderStateShard.LEQUAL_DEPTH_TEST
				&& state.writeMaskState == RenderStateShard.COLOR_WRITE && state.colorLogicState == RenderStateShard.NO_COLOR_LOGIC;
	}

	public boolean isEmpty() {
		return batches.isEmpty();
	}

	public void draw() {
		// Drawing must not fail halfway and leave the rest for the next frame
		try {
			for (var batch : batches) {
				batch.parts().damascium$drawParts();
				var mesh = batch.builder.build();
				if (mesh != null) {
					if (batch.type.sortOnUpload() && !BackToFront.sort(mesh, batch.room, RenderSystem.getVertexSorting())) {
						mesh.sortQuads(batch.room, RenderSystem.getVertexSorting());
					}
					batch.type.draw(mesh);
				}
			}
		} finally {
			clear();
		}
	}

	void clear() {
		batches.clear();
		order.clear();
		last = null;
		round++;
		if (kinds.size() > KNOWN_TYPES) {
			kinds.clear();
		}
	}
}
