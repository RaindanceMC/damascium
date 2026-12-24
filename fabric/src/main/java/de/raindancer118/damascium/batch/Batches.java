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
 * Collects what entities and block entities draw, and draws it by render type. Minecraft draws right away whenever the type changes, so
 * with mixed animals every single one is a draw call of its own. {@link DrawOrder} decides what may be drawn together.
 */
public final class Batches {
	/**
	 * What a render type means for the order.
	 *
	 * @param cutout separates the opaque parts of a type that blends, or null if the type cannot have any
	 * @param patternKey stands in the order for patterns that lie on something solid, or null if the type is not made for patterns
	 */
	private record TypeInfo(boolean blends, CutoutConsumer cutout, Object patternKey) {}

	/** One buffer, and what is drawn to it. */
	private record Batch(RenderType type, boolean solid, BufferBuilder builder, ByteBufferBuilder memory) {
		PartSink parts() {
			return (PartSink) builder;
		}
	}

	/** Only switched off to compare. */
	public static boolean isOn = true;
	/** True while a shader pack draws. Its programs need finished vertices, and it decides itself what blends. */
	public static boolean isPlain;
	/** Types with moving textures are new ones in every frame, so they must not pile up. */
	static final int MAX_KNOWN_TYPES = 2048;
	private static final int INITIAL_BUFFER_BYTES = 64 * 1024;
	private static final int[] NOTHING = {};

	private final DrawOrder<Object> order = new DrawOrder<>();
	/** In the order in which they are drawn. */
	private final List<Batch> batches = new ArrayList<>();
	/** The memory of the batches, which stays for the next frame. */
	private final List<ByteBufferBuilder> buffers = new ArrayList<>();
	private final Map<RenderType, TypeInfo> typeInfos = new IdentityHashMap<>();
	/** The last batch and its key in the order, because most parts go where the one before went. */
	private Object lastKey;
	private Batch lastBatch;
	/** The number of the entity or block entity that is drawing. */
	private int thing;
	/** While a banner draws, whose patterns lie on its cloth: lemma 20 of docs/PROOF.md. */
	private boolean isOnCloth;
	private int round = 1;

	/** All recordings are of the other kind then, or belong to another pack. */
	public static void setPlain(boolean isPlain) {
		if (Batches.isPlain != isPlain) {
			Batches.isPlain = isPlain;
			StaticBlockEntities.invalidate();
		}
	}

	/** Has to be called before the next entity or block entity draws. */
	public void next() {
		order.next();
		thing++;
		lastKey = null;
	}

	void setOnCloth(boolean isOnCloth) {
		this.isOnCloth = isOnCloth;
	}

	/** @return a number that grows whenever everything was drawn */
	int round() {
		return round;
	}

	int knownTypeCount() {
		return typeInfos.size();
	}

	public boolean isEmpty() {
		return batches.isEmpty();
	}

	/** @return where the vertices of this type go */
	public VertexConsumer getBuffer(RenderType type) {
		var info = typeInfo(type);
		if (isOnCloth && info.patternKey != null) {
			return pick(type, info.patternKey, false).builder;
		}
		return separatesSolid(info) ? info.cutout : pick(type, type, info.blends).builder;
	}

	/** @see Batching#damascium$sink */
	public PartSink sink(RenderType type, boolean solid) {
		var info = typeInfo(type);
		if (!solid) {
			return pick(type, type, info.blends).parts();
		}
		if (info.patternKey != null) {
			return pick(type, info.patternKey, false).parts();
		}
		return separatesSolid(info) ? pick(type, info.cutout.solidKey, false).parts() : null;
	}

	/** @return where the vertices of a type go that blends */
	BufferBuilder blendedBuffer(RenderType type) {
		return pick(type, type, true).builder;
	}

	/**
	 * @param key stands for the opaque parts in the order
	 * @return where the opaque parts of a type go that blends
	 */
	PartSink solidSink(RenderType type, Object key) {
		return (lastKey == key ? lastBatch : pick(type, key, false)).parts();
	}

	private static boolean separatesSolid(TypeInfo info) {
		return !isPlain && info.cutout != null && info.cutout.startPart();
	}

	private Batch pick(RenderType type, Object key, boolean blends) {
		int index = order.pick(key, blends, type.canConsolidateConsecutiveGeometry());
		if (order.isNew()) {
			batches.add(index, create(type, key != type, blends));
		}
		lastKey = key;
		lastBatch = batches.get(index);
		lastBatch.parts().damascium$beginThing(thing);
		return lastBatch;
	}

	private Batch create(RenderType type, boolean solid, boolean blends) {
		if (batches.size() == buffers.size()) {
			buffers.add(new ByteBufferBuilder(INITIAL_BUFFER_BYTES));
		}
		var memory = buffers.get(batches.size());
		var batch = new Batch(type, solid, new BufferBuilder(memory, type.mode(), type.format()), memory);
		if (!isPlain) {
			batch.parts().damascium$enableParts(type, blends, solid);
		}
		return batch;
	}

	private TypeInfo typeInfo(RenderType type) {
		var known = typeInfos.get(type);
		return known != null ? known : addTypeInfo(type);
	}

	private TypeInfo addTypeInfo(RenderType type) {
		var info = new TypeInfo(blends(type), CutoutConsumer.couldBeSolid(type) ? new CutoutConsumer(this, type) : null,
				isPattern(type) ? new Object() : null);
		typeInfos.put(type, info);
		return info;
	}

	/** @return true for anything but a solid surface that depth sorts out on its own */
	private static boolean blends(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType composite)) {
			return true;
		}
		var state = composite.state();
		return state.transparencyState != RenderStateShard.NO_TRANSPARENCY || state.depthTestState != RenderStateShard.LEQUAL_DEPTH_TEST
				|| state.writeMaskState != RenderStateShard.COLOR_DEPTH_WRITE || state.colorLogicState != RenderStateShard.NO_COLOR_LOGIC
				|| composite.sortOnUpload();
	}

	/** @return whether the type colours what is there and leaves the depth alone */
	private static boolean isPattern(RenderType type) {
		if (!(type instanceof RenderType.CompositeRenderType composite) || type.format() != DefaultVertexFormat.NEW_ENTITY) {
			return false;
		}
		var state = composite.state();
		return state.transparencyState == RenderStateShard.TRANSLUCENT_TRANSPARENCY
				&& state.depthTestState == RenderStateShard.LEQUAL_DEPTH_TEST
				&& state.writeMaskState == RenderStateShard.COLOR_WRITE && state.colorLogicState == RenderStateShard.NO_COLOR_LOGIC;
	}

	public void draw() {
		// Must not fail halfway and leave the rest for the next frame
		try {
			for (var batch : batches) {
				batch.parts().damascium$drawParts();
				var mesh = batch.builder.build();
				if (mesh != null) {
					if (batch.type.sortOnUpload() && !BackToFront.sort(mesh, batch.memory, RenderSystem.getVertexSorting())) {
						mesh.sortQuads(batch.memory, RenderSystem.getVertexSorting());
					}
					batch.type.draw(mesh);
				}
			}
		} finally {
			clear();
		}
	}

	/** @return everything since the last time, which is not drawn then. Null if it cannot be repeated. */
	Recording.Strip[] record() {
		var strips = new Recording.Strip[batches.size()];
		boolean isRepeatable = true;
		try {
			for (int i = 0; i < strips.length; i++) {
				strips[i] = record(batches.get(i));
				isRepeatable &= strips[i] != null;
			}
		} finally {
			clear();
		}
		return isRepeatable ? strips : null;
	}

	/** @return null for lines and other shapes whose vertices cannot be put behind those of somebody else */
	private static Recording.Strip record(Batch batch) {
		var parts = isPlain ? null : batch.parts().damascium$takePartBatch();
		var partInts = NOTHING;
		var faceInts = NOTHING;
		if (parts != null) {
			partInts = parts.copyParts();
			faceInts = parts.copyFaces();
			parts.release();
		}
		try (var mesh = batch.builder.build()) {
			if (mesh == null) {
				return new Recording.Strip(batch.type, batch.solid, partInts, faceInts, NOTHING, 0);
			}
			var state = mesh.drawState();
			if (state.mode() != VertexFormat.Mode.QUADS && state.mode() != VertexFormat.Mode.TRIANGLES) {
				return null;
			}
			int count = state.vertexCount();
			var vertices = PartBatch.toArray(MemoryUtil.memAddress(mesh.vertexBuffer()), count * state.format().getVertexSize() / 4);
			return new Recording.Strip(batch.type, batch.solid, partInts, faceInts, vertices, count);
		}
	}

	void clear() {
		batches.clear();
		order.clear();
		lastKey = null;
		round++;
		if (typeInfos.size() > MAX_KNOWN_TYPES) {
			typeInfos.clear();
		}
	}
}
