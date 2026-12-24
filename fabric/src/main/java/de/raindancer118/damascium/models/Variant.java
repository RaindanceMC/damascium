package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** One of the looks a pack gives a model, ready to be put into as many of Minecraft's models as there are. */
final class Variant {
	/** Moves nothing */
	private static final Motion STILL = new Motion() {
		@Override
		public void run(net.minecraft.client.model.geom.ModelPart[] parts, float[] left, double[] memory, double[] shared, double[] around,
				double[] room) {}
	};

	final String name;
	final Shape shape;
	final Program program;
	/** All that expressions ask for or move */
	final List<Bone> bones;
	private final ModelNames.Model model;
	/** Those of Minecraft's model, by where they are */
	private final Map<String, Bone> parts = new HashMap<>();
	private CompletableFuture<Motion> weaving;
	private Motion motion = STILL;
	double[] room = {};

	/** @param complain about lines that cannot be read. The others still count */
	Variant(String name, Shape shape, ModelNames.Model model, Consumer<String> complain) {
		this.name = name;
		this.shape = shape;
		this.model = model;
		program = new Program(this::find);
		var unknown = new LinkedHashSet<String>();
		for (var piece : shape.pieces()) {
			if (!model.parts().containsKey(piece.part)) {
				unknown.add(piece.part);
			}
			add(piece, complain);
		}
		if (!unknown.isEmpty()) {
			complain.accept("There are no parts " + unknown);
		}
		for (var piece : shape.pieces()) {
			if (!isApart(piece)) {
				shift(piece.pieces, piece.translate);
			}
		}
		var used = new LinkedHashSet<Bone>();
		program.results.keySet().stream().filter(place -> place.bone() != null).forEach(place -> used.add(place.bone()));
		program.loaded.stream().filter(place -> place.bone() != null).forEach(place -> used.add(place.bone()));
		bones = List.copyOf(used);
	}

	private void add(Shape.Piece piece, Consumer<String> complain) {
		for (var line : piece.lines) {
			try {
				program.add(line.name(), line.expression(), piece);
			} catch (Broken broken) {
				complain.accept(line.name() + ": " + broken.getMessage());
			}
		}
		for (var child : piece.pieces) {
			add(child, complain);
		}
	}

	/**
	 * @return whether a piece that is in no other needs a part of its own. Most only say where their boxes are, which can go right into
	 * Minecraft's part.
	 */
	static boolean isApart(Shape.Piece piece) {
		return piece.isTurned() || piece.bone.isUsed || piece.texture != null;
	}

	private static void shift(List<Shape.Piece> pieces, float[] by) {
		for (var piece : pieces) {
			piece.bone.x = by[0];
			piece.bone.y = by[1];
			piece.bone.z = by[2];
		}
	}

	/**
	 * See the documentation about how to name a part in an expression: Minecraft's come before those of the pack, and colons lead further
	 * down.
	 */
	private Bone find(String name, Channel channel, Shape.Piece from) {
		var words = name.split(":");
		if (words.length == 0) {
			return null;
		}
		if (words.length == 1 && !words[0].equals("this")) {
			var part = part(words[0].equals("part") ? from.part : words[0], channel);
			if (part != null) {
				return part;
			}
		}
		Shape.Piece piece = null;
		List<Shape.Piece> among = null;
		if (words[0].equals("this")) {
			piece = from;
		} else if (words[0].equals("part") || model.parts().containsKey(words[0])) {
			var part = words[0].equals("part") ? from.part : words[0];
			among = shape.pieces().stream().filter(any -> any.part.equals(part)).toList();
		} else {
			piece = find(shape.pieces(), words[0]);
		}
		for (int i = 1; i < words.length; i++) {
			piece = among != null ? find(among, words[i]) : piece == null ? null : piece.find(words[i]);
			among = null;
		}
		return piece == null ? null : piece.bone;
	}

	private static Shape.Piece find(List<Shape.Piece> pieces, String id) {
		for (var piece : pieces) {
			var found = piece.id.equals(id) ? piece : piece.find(id);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private Bone part(String name, Channel channel) {
		var where = model.parts().get(name);
		return where == null ? null
				: parts.computeIfAbsent(channel == Channel.RZ ? where.content() : where.path(), path -> new Bone(path, null));
	}

	/** Notes what this one wants to know from the frame before. */
	void register(Slots memory, Slots shared) {
		for (var place : program.loaded) {
			switch (place.kind()) {
				case MEMORY -> memory.add(place.name(), 0);
				case SHARED -> shared.add(place.name(), 0);
				case PART -> {
					if (program.results.containsKey(place)) {
						// What Minecraft's parts have at first is up to Minecraft
						memory.add(Weaver.Wiring.name(name, place),
								place.bone().piece == null ? Double.NaN : place.bone().piece.first(place.channel()));
					}
				}
				default -> {
				}
			}
		}
	}

	void weave(Slots memory, Slots shared, Executor executor) {
		if (!program.results.isEmpty()) {
			weaving = CompletableFuture.supplyAsync(() -> {
				var weaver = new Weaver(name, program, new Weaver.Wiring(bones, memory, shared));
				var woven = weaver.weave();
				room = new double[weaver.roomCount()];
				return woven;
			}, executor);
		}
	}

	Motion motion() {
		if (weaving != null) {
			motion = weaving.join();
			weaving = null;
		}
		return motion;
	}

	/** @return whether it looks different although Minecraft moves its parts to the same places */
	boolean isRestless() {
		return program.results.values().stream().anyMatch(Variant::isRestless);
	}

	private static boolean isRestless(Term term) {
		return term.kind == Term.Kind.INPUT || term.kind == Term.Kind.LOAD && ((Place) term.what).kind() != Place.Kind.PART
				|| Terms.LIVELY.contains(term.what) || Arrays.stream(term.of).anyMatch(Variant::isRestless);
	}

	/** @return where Minecraft's parts are that give way to those of the pack */
	Set<String> replaced() {
		var all = new LinkedHashSet<String>();
		for (var piece : shape.pieces()) {
			var where = model.parts().get(piece.part);
			if (where != null && !piece.isAttached && !where.path().isEmpty()) {
				all.add(where.path());
			}
		}
		return all;
	}

	/** @return the pieces by the part of Minecraft's model that gets them */
	Map<String, List<Shape.Piece>> content() {
		var all = new HashMap<String, List<Shape.Piece>>();
		for (var piece : shape.pieces()) {
			var where = model.parts().get(piece.part);
			if (where != null) {
				all.computeIfAbsent(where.content(), any -> new ArrayList<>()).add(piece);
			}
		}
		return all;
	}

	/** @return whether something asks for this about a part, or changes it */
	boolean minds(Bone bone, Channel channel) {
		var place = Place.of(bone, channel);
		return program.results.containsKey(place) || program.loaded.contains(place);
	}

	boolean changesAround() {
		return program.results.keySet().stream().anyMatch(place -> place.kind() == Place.Kind.AROUND);
	}
}
