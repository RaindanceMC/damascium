package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.mixin.shading.LivingEntityRendererAccessor;
import de.raindancer118.damascium.shaders.RenderStage;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.lwjgl.system.MemoryUtil;

/**
 * Keeps what entities drew to the shadow map, because the picture shows the very same a moment later. See docs/proof/shading.md, 10.
 *
 * <p>An entity draws between {@link #record} and {@link #finish}, and its vertices are copied then. {@link #repeat} puts them into the same
 * buffers again.
 */
public final class EntityReplay {
	/** Only the benchmark turns it off. */
	public static boolean on = true;
	private static final int START_BYTES = 1 << 20;
	/** Create's drawing of these depends on nothing but the entity, the world and the time. */
	private static final Set<String> CONTRAPTIONS = Set.of("com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer",
			"com.simibubi.create.content.contraptions.render.OrientedContraptionEntityRenderer");

	/** A builder that can be read while it is written. */
	public interface Source {
		/** @return how many vertices there are, -1 if they cannot be copied */
		int damascium$count();

		int damascium$vertexSize();

		/** Copies vertices, and only right after {@link #damascium$count} allowed it. */
		void damascium$copy(int first, int count, long to);

		/** @return what these vertices belong to, counted from the first of them */
		List<VertexMarks.Run> damascium$runs(int first, int count);

		void damascium$add(long from, int count, List<VertexMarks.Run> runs);

		/**
		 * Remembers a number.
		 * @return the one before
		 */
		int damascium$touch(int number);
	}

	/** What went to a builder from one time that somebody asked for it to the next. */
	private static final class Piece {
		RenderType type;
		/** Null once it is copied. */
		Source builder;
		/** The vertices in the builder, the end is -1 as long as nobody has asked for it again. */
		int first;
		int end;
		/** Where they are in {@link #memory}, in bytes. */
		int at;
		List<VertexMarks.Run> runs;
	}

	/** One entity, with everything that its vertices depend on. */
	private static final class Recording {
		double x;
		double y;
		double z;
		float yaw;
		float partialTick;
		int light;
		RenderStage stage;
		/** Its {@link #pieces}. */
		int from;
		int to;
	}

	/** Notes which buffers an entity asks for. Has to be Minecraft's own kind of source, because others may ask whether it is one. */
	private final class Recorder extends MultiBufferSource.BufferSource {
		Recorder() {
			super(null, new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>());
		}

		@Override
		public VertexConsumer getBuffer(RenderType type) {
			var buffer = source.getBuffer(type);
			if (buffer instanceof Source builder) {
				noteRequest(type, builder);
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

	private final Recorder recorder = new Recorder();
	/** By renderer, whether it always draws the same. */
	private final Reference2BooleanOpenHashMap<EntityRenderer<?>> known = new Reference2BooleanOpenHashMap<>();
	/** By entity, the number of its recording, -1 for none. */
	private final Reference2IntOpenHashMap<Object> numbers = new Reference2IntOpenHashMap<>();
	/** Both hold all that were ever needed at once, only the first {@link #recordingCount} and {@link #pieceCount} count. */
	private final List<Recording> recordings = new ArrayList<>();
	private final List<Piece> pieces = new ArrayList<>();
	private int recordingCount;
	private int pieceCount;
	/** Where both passes draw to, null between two pictures. */
	private MultiBufferSource.BufferSource source;
	/** What is drawing right now. */
	private Object subject;
	/** Whether it does something that cannot be repeated. */
	private boolean isSpoiled;
	/** The copied vertices, its size and how much of that is used, in bytes. */
	private long memory;
	private int size;
	private int written;

	EntityReplay() {
		numbers.defaultReturnValue(-1);
	}

	/** Whether drawing with it twice in a picture gives the same twice. */
	boolean knows(EntityRenderer<?> renderer) {
		return known.computeIfAbsent(renderer, asked -> isKnown((EntityRenderer<?>) asked));
	}

	private static boolean isKnown(EntityRenderer<?> renderer) {
		if (ForeignMixins.isIn(EntityRenderDispatcher.class) || ForeignMixins.isIn(ModelPart.class)
				|| ForeignMixins.isIn(ModelPart.Cube.class)) {
			return false;
		}
		if (CONTRAPTIONS.contains(renderer.getClass().getName())) {
			return !ForeignMixins.isIn(renderer.getClass()) && isMinecrafts(renderer.getClass().getSuperclass());
		}
		// Endermen shiver by chance
		if (renderer instanceof EndermanRenderer || !isMinecrafts(renderer.getClass())) {
			return false;
		}
		return !(renderer instanceof LivingEntityRendererAccessor living) || isMinecrafts(living.damascium$model().getClass())
				&& living.damascium$layers().stream().allMatch(layer -> isMinecrafts(layer.getClass()));
	}

	/** Whether neither the class nor any that it comes from belongs to a mod or was changed by one. */
	static boolean isMinecrafts(Class<?> type) {
		return type == Object.class || (type.getName().startsWith("net.minecraft.") || CONTRAPTIONS.contains(type.getName()))
				&& !ForeignMixins.isIn(type) && isMinecrafts(type.getSuperclass());
	}

	/** @param source where both passes draw to */
	void begin(MultiBufferSource.BufferSource source) {
		forget();
		this.source = source;
	}

	/** @return where this thing has to draw to. Nothing else may until {@link #finish} */
	MultiBufferSource record(Object subject, double x, double y, double z, float yaw, float partialTick, int light) {
		this.subject = subject;
		isSpoiled = false;
		if (recordings.size() == recordingCount) {
			recordings.add(new Recording());
		}
		var next = recordings.get(recordingCount);
		next.x = x;
		next.y = y;
		next.z = z;
		next.yaw = yaw;
		next.partialTick = partialTick;
		next.light = light;
		next.stage = VertexMarks.stage;
		next.from = pieceCount;
		return recorder;
	}

	private void noteRequest(RenderType type, Source builder) {
		int count = builder.damascium$count();
		if (count < 0) {
			isSpoiled = true;
			return;
		}
		if (pieceCount == pieces.size()) {
			pieces.add(new Piece());
		}
		int before = builder.damascium$touch(pieceCount);
		if (before >= recordings.get(recordingCount).from && before < pieceCount && pieces.get(before).builder == builder) {
			pieces.get(before).end = count;
		}
		var piece = pieces.get(pieceCount++);
		piece.type = type;
		piece.builder = builder;
		piece.first = count;
		piece.end = -1;
	}

	/** What is being recorded has drawn something past its buffers, or asked who is looking. So it cannot be repeated. */
	void spoil() {
		isSpoiled = true;
	}

	/**
	 * The thing is done.
	 * @return whether it can be repeated
	 */
	boolean finish() {
		var last = recordings.get(recordingCount);
		int start = written;
		boolean isComplete = !isSpoiled && subject != null;
		for (int i = last.from; i < pieceCount; i++) {
			var piece = pieces.get(i);
			isComplete = isComplete && copy(piece);
			piece.builder = null;
		}
		if (isComplete) {
			last.to = pieceCount;
			numbers.put(subject, recordingCount++);
		} else {
			pieceCount = last.from;
			written = start;
		}
		subject = null;
		return isComplete;
	}

	/** @return false if the vertices of the builder are gone */
	private boolean copy(Piece piece) {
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
			piece.builder.damascium$copy(piece.first, vertices, memory + piece.at);
			piece.runs = piece.builder.damascium$runs(piece.first, vertices);
		}
		return true;
	}

	private void reserve(int bytes) {
		if (written + bytes > size) {
			size = Math.max(Math.max(START_BYTES, 2 * size), written + bytes);
			memory = MemoryUtil.nmemReallocChecked(memory, size);
		}
		written += bytes;
	}

	/** @return false if it has to be drawn in the usual way */
	boolean repeat(Object subject, double x, double y, double z, float yaw, float partialTick, int light, MultiBufferSource to) {
		int number = to == source ? numbers.getInt(subject) : -1;
		if (number < 0) {
			return false;
		}
		var same = recordings.get(number);
		if (same.x != x || same.y != y || same.z != z || same.yaw != yaw || same.partialTick != partialTick || same.light != light
				|| same.stage != VertexMarks.stage) {
			return false;
		}
		for (int i = same.from; i < same.to; i++) {
			var piece = pieces.get(i);
			var builder = (Source) to.getBuffer(piece.type);
			if (piece.end > piece.first) {
				builder.damascium$add(memory + piece.at, piece.end - piece.first, piece.runs);
			}
		}
		return true;
	}

	/** Entities belong to a level, and that must not stay when the player leaves. */
	void forget() {
		numbers.clear();
		for (int i = 0; i < pieceCount; i++) {
			pieces.get(i).type = null;
			pieces.get(i).runs = null;
		}
		recordingCount = 0;
		pieceCount = 0;
		written = 0;
		source = null;
	}

	void delete() {
		forget();
		known.clear();
		MemoryUtil.nmemFree(memory);
		memory = 0;
		size = 0;
	}
}
