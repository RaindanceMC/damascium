package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.model.geom.ModelPart;

/** One of the looks a pack gives a model, ready to be put into as many of Minecraft's models as there are. */
final class Variant {
	/** Moves nothing. */
	private static final Motion STILL = new Motion() {
		@Override
		public void run(ModelPart[] parts, float[] written, double[] memory, double[] shared, double[] around, double[] scratch) {}
	};

	final String name;
	final Shape shape;
	final Program program;
	/** All that expressions ask for or move. */
	final List<Bone> bones;
	private final ModelNames.Model model;
	/** Those of Minecraft's model, by where they are. */
	private final Map<String, Bone> parts = new HashMap<>();
	/** Null once somebody waited for it. */
	private CompletableFuture<Motion> weaving;
	private Motion motion = STILL;
	/** What {@link #motion} needs besides, see {@link Motion#run}. */
	double[] scratch = {};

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
		bones = Stream.concat(program.results.keySet().stream(), program.loaded.stream()).map(Place::bone).filter(Objects::nonNull)
				.distinct().toList();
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

	/** Tells pieces where the one around them would have been. */
	private static void shift(List<Shape.Piece> pieces, float[] by) {
		for (var piece : pieces) {
			piece.bone.x = by[0];
			piece.bone.y = by[1];
			piece.bone.z = by[2];
		}
	}

	/**
	 * Finds a part by its name in an expression. Minecraft's come before those of the pack, colons lead further down: head:nose. "this" is
	 * the piece that has the expression, "part" the part of Minecraft that it belongs to.
	 */
	private Bone find(String name, Channel channel, Shape.Piece from) {
		var words = name.split(":");
		if (words.length == 0) {
			return null;
		}
		var first = words[0].equals("part") ? from.part : words[0];
		if (words[0].equals("this")) {
			return bone(from, words, 1);
		}
		if (words.length == 1) {
			var part = part(first, channel);
			if (part != null) {
				return part;
			}
		}
		if (words[0].equals("part") || model.parts().containsKey(first)) {
			var among = shape.pieces().stream().filter(piece -> piece.part.equals(first)).toList();
			return words.length == 1 ? null : bone(find(among, words[1]), words, 2);
		}
		return bone(find(shape.pieces(), first), words, 1);
	}

	/**
	 * Goes further down.
	 *
	 * @param piece may be null
	 * @param next the first word that is not found yet
	 */
	private static Bone bone(Shape.Piece piece, String[] words, int next) {
		for (int i = next; i < words.length && piece != null; i++) {
			piece = piece.find(words[i]);
		}
		return piece == null ? null : piece.bone;
	}

	/** @return the first piece that is called like that, one of these or one in them */
	private static Shape.Piece find(List<Shape.Piece> pieces, String id) {
		for (var piece : pieces) {
			var found = piece.id.equals(id) ? piece : piece.find(id);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	/** @return null if Minecraft's model has no such part */
	private Bone part(String name, Channel channel) {
		var where = model.parts().get(name);
		if (where == null) {
			return null;
		}
		// Minecraft tilts the part with the cubes, and moves everything else about the one around it
		var path = channel == Channel.RZ ? where.content() : where.path();
		return parts.computeIfAbsent(path, any -> new Bone(path, null));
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
						memory.add(Wiring.name(name, place),
								place.bone().piece == null ? Double.NaN : place.bone().piece.first(place.channel()));
					}
				}
				default -> {
				}
			}
		}
	}

	/** Starts to make the class for the expressions. */
	void weave(Slots memory, Slots shared, Executor executor) {
		if (!program.results.isEmpty()) {
			weaving = CompletableFuture.supplyAsync(() -> {
				var weaver = new Weaver(program, new Wiring(name, bones, memory, shared));
				var woven = weaver.weave();
				scratch = new double[weaver.scratchSize()];
				return woven;
			}, executor);
		}
	}

	/** Waits until the class is there. */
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
		boolean isVariable = term.kind == Term.Kind.LOAD && ((Place) term.what).kind() != Place.Kind.PART;
		return isVariable || term.kind == Term.Kind.INPUT || Terms.LIVELY.contains(term.what)
				|| Arrays.stream(term.of).anyMatch(Variant::isRestless);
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
	boolean uses(Bone bone, Channel channel) {
		var place = Place.of(bone, channel);
		return program.results.containsKey(place) || program.loaded.contains(place);
	}

	boolean changesAround() {
		return program.results.keySet().stream().anyMatch(place -> place.kind() == Place.Kind.AROUND);
	}
}
