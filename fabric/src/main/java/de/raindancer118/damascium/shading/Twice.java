package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.mixin.shading.LivingEntityRendererAccessor;
import de.raindancer118.damascium.shaders.RenderStage;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/** Keeps what entities drew to the shadow map, because the picture shows the very same a moment later. See docs/proof/shading.md, 10. */
public final class Twice {
	/** Off only to compare. */
	public static boolean on = true;
	private static final int START_SIZE = 1 << 20;
	/** Create's drawing of these depends on nothing but the entity, the world and the time. */
	private static final Set<String> CONTRAPTIONS = Set.of("com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer",
		"com.simibubi.create.content.contraptions.render.OrientedContraptionEntityRenderer");

	/** A builder that can be read while it is written */
	public interface Source {
		/** @return how many vertices there are, -1 if they cannot be copied */
		int damascium$count();

		int damascium$vertexSize();

		/** Copies vertices, and only right after {@link #damascium$count} allowed it. */
		void damascium$copy(int first, int count, long to);

		/** @return what these vertices belong to, counted from the first of them */
		List<Marks.Run> damascium$runs(int first, int count);

		void damascium$add(long from, int count, List<Marks.Run> runs);

		/** Remembers a number. @return the one before */
		int damascium$touch(int number);
	}

	/** What went to a builder from one time that somebody asked for it to the next */
	private static final class Piece {
		RenderType type;
		Source builder;
		int first;
		int end;
		int at;
		List<Marks.Run> runs;
	}

	private static final class Kept {
		double x;
		double y;
		double z;
		float yaw;
		float partialTick;
		int light;
		RenderStage stage;
		int from;
		int to;
	}

	/** Minecraft's own kind of source, because others may ask whether it is one. */
	private final class Ear extends MultiBufferSource.BufferSource {
		Ear() {
			super(null, new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>());
		}

		@Override
		public VertexConsumer getBuffer(RenderType type) {
			var buffer = source.getBuffer(type);
			if (buffer instanceof Source builder) {
				touch(type, builder);
			} else {
				isSpoiled = true;
			}
			return buffer;
		}

		@Override
		public void endLastBatch() {
			source.endLastBatch();
		}

		@Override
		public void endBatch() {
			source.endBatch();
		}

		@Override
		public void endBatch(RenderType type) {
			source.endBatch(type);
		}
	}

	private final Ear ear = new Ear();
	private final Reference2BooleanOpenHashMap<EntityRenderer<?>> known = new Reference2BooleanOpenHashMap<>();
	private final Reference2IntOpenHashMap<Object> places = new Reference2IntOpenHashMap<>();
	/** Both hold all that were ever needed at once, only the first {@link #things} and {@link #used} count. */
	private final List<Kept> kept = new ArrayList<>();
	private final List<Piece> pieces = new ArrayList<>();
	private int things;
	private int used;
	private MultiBufferSource.BufferSource source;
	private Object thing;
	private boolean isSpoiled;
	private long room;
	private int size;
	private int written;

	Twice() {
		places.defaultReturnValue(-1);
	}

	/** Whether drawing with it twice in a picture gives the same twice */
	boolean knows(EntityRenderer<?> renderer) {
		return known.computeIfAbsent(renderer, asked -> isKnown((EntityRenderer<?>) asked));
	}

	private static boolean isKnown(EntityRenderer<?> renderer) {
		if (!isUnchanged(EntityRenderDispatcher.class) || !isUnchanged(ModelPart.class) || !isUnchanged(ModelPart.Cube.class)) {
			return false;
		}
		if (CONTRAPTIONS.contains(renderer.getClass().getName())) {
			return isUnchanged(renderer.getClass()) && isMinecrafts(renderer.getClass().getSuperclass());
		}
		// Endermen shiver by chance
		if (renderer instanceof EndermanRenderer || !isMinecrafts(renderer.getClass())) {
			return false;
		}
		return !(renderer instanceof LivingEntityRendererAccessor living) || isMinecrafts(living.damascium$model().getClass())
			&& living.damascium$layers().stream().allMatch(layer -> isMinecrafts(layer.getClass()));
	}

	static boolean isMinecrafts(Class<?> type) {
		return type == Object.class || (type.getName().startsWith("net.minecraft.") || CONTRAPTIONS.contains(type.getName())) && isUnchanged(type) && isMinecrafts(type.getSuperclass());
	}

	/** Whether no other mod reaches into it */
	private static boolean isUnchanged(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(method -> method.getAnnotation(MixinMerged.class))
			.allMatch(merged -> merged == null || merged.mixin().startsWith("de.raindancer118.damascium.") || merged.mixin().startsWith("net.fabricmc.fabric."));
	}

	/** @param source where both passes draw to */
	void begin(MultiBufferSource.BufferSource source) {
		forget();
		this.source = source;
	}

	/** @return where this thing has to draw to. Nothing else may until {@link #keep} */
	MultiBufferSource listen(Object thing, double x, double y, double z, float yaw, float partialTick, int light) {
		this.thing = thing;
		isSpoiled = false;
		if (kept.size() == things) {
			kept.add(new Kept());
		}
		var next = kept.get(things);
		next.x = x;
		next.y = y;
		next.z = z;
		next.yaw = yaw;
		next.partialTick = partialTick;
		next.light = light;
		next.stage = Marks.stage;
		next.from = used;
		return ear;
	}

	private void touch(RenderType type, Source builder) {
		int count = builder.damascium$count();
		if (count < 0) {
			isSpoiled = true;
			return;
		}
		if (used == pieces.size()) {
			pieces.add(new Piece());
		}
		int before = builder.damascium$touch(used);
		if (before >= kept.get(things).from && before < used && pieces.get(before).builder == builder) {
			pieces.get(before).end = count;
		}
		var piece = pieces.get(used++);
		piece.type = type;
		piece.builder = builder;
		piece.first = count;
		piece.end = -1;
	}

	/** Whatever was drawn since {@link #listen} is more or less than what is in the buffers. */
	void spoil() {
		isSpoiled = true;
	}

	/** The thing is done. @return whether it can be repeated */
	boolean keep() {
		var last = kept.get(things);
		int start = written;
		boolean isWhole = !isSpoiled && thing != null;
		for (int i = last.from; i < used; i++) {
			var piece = pieces.get(i);
			isWhole = isWhole && take(piece);
			piece.builder = null;
		}
		if (isWhole) {
			last.to = used;
			places.put(thing, things++);
		} else {
			used = last.from;
			written = start;
		}
		thing = null;
		return isWhole;
	}

	private boolean take(Piece piece) {
		int count = piece.builder.damascium$count();
		if (count < 0) {
			return false;
		}
		int vertices = (piece.end < 0 ? count : piece.end) - piece.first;
		piece.at = written;
		piece.end = piece.first + vertices;
		int bytes = vertices * piece.builder.damascium$vertexSize();
		if (vertices > 0) {
			reserve(bytes);
			piece.builder.damascium$copy(piece.first, vertices, room + piece.at);
			piece.runs = piece.builder.damascium$runs(piece.first, vertices);
		}
		return true;
	}

	private void reserve(int bytes) {
		if (written + bytes > size) {
			size = Math.max(Math.max(START_SIZE, 2 * size), written + bytes);
			room = MemoryUtil.nmemReallocChecked(room, size);
		}
		written += bytes;
	}

	/** @return false if it has to be drawn in the usual way */
	boolean repeat(Object thing, double x, double y, double z, float yaw, float partialTick, int light, MultiBufferSource to) {
		int place = to == source ? places.getInt(thing) : -1;
		if (place < 0) {
			return false;
		}
		var same = kept.get(place);
		if (same.x != x || same.y != y || same.z != z || same.yaw != yaw || same.partialTick != partialTick || same.light != light || same.stage != Marks.stage) {
			return false;
		}
		for (int i = same.from; i < same.to; i++) {
			var piece = pieces.get(i);
			var builder = (Source) to.getBuffer(piece.type);
			if (piece.end > piece.first) {
				builder.damascium$add(room + piece.at, piece.end - piece.first, piece.runs);
			}
		}
		return true;
	}

	/** Entities belong to a level, and that must not stay when the player leaves. */
	void forget() {
		places.clear();
		for (int i = 0; i < used; i++) {
			pieces.get(i).type = null;
			pieces.get(i).runs = null;
		}
		things = 0;
		used = 0;
		written = 0;
		source = null;
	}

	void delete() {
		forget();
		known.clear();
		MemoryUtil.nmemFree(room);
		room = 0;
		size = 0;
	}
}
