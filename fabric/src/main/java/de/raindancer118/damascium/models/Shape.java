package de.raindancer118.damascium.models;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.Direction;

/**
 * A model as a pack describes it, in a .jem file.
 *
 * @param texture that the entity gets instead of its own, or null
 * @param shadow size of the shadow in blocks, or negative for Minecraft's
 */
record Shape(String texture, float shadow, List<Piece> pieces) {
	/**
	 * A box, the way around that Minecraft's models have. Y points down.
	 *
	 * @param faces for each side of the box, in the order of Direction, two corners of the texture, or null if it is left out. The whole
	 * array is null if the texture is wrapped around the box as usual
	 * @param from its corner with the lowest numbers
	 * @param grow how far it is larger than its size on each side, without an effect on the texture
	 */
	record Box(float u, float v, float[][] faces, float[] from, float[] size, float[] grow) {}

	/** One line of an animation. */
	record Line(String name, String expression) {}

	/** A part of the pack, with boxes and other pieces in it. */
	static final class Piece {
		String id = "";
		/** Of Minecraft's model, for those that are not in another piece. */
		String part = "";
		/** Whether Minecraft's part stays there as well. */
		boolean isAttached;
		/** null for the one of the model. */
		String texture;
		/** Size of the texture that the boxes count in. */
		float width = 64;
		float height = 32;
		boolean mirrorsU;
		boolean mirrorsV;
		final float[] translate = new float[3];
		/** In radians. */
		final float[] rotate = new float[3];
		float scale = 1;
		final List<Box> boxes = new ArrayList<>();
		final List<Piece> pieces = new ArrayList<>();
		final List<Line> lines = new ArrayList<>();
		/** What stands for this piece in expressions. */
		final Bone bone = new Bone(null, this);

		/** @return what it has before anything moves, a truth as 0 or 1 */
		float first(Channel channel) {
			return switch (channel) {
				case TX, TY, TZ -> translate[channel.ordinal()];
				case RX, RY, RZ -> rotate[channel.ordinal() - 3];
				case SX, SY, SZ -> scale;
				default -> 1;
			};
		}

		/** @return whether it is more than a place where boxes and pieces begin */
		boolean isTurned() {
			return rotate[0] != 0 || rotate[1] != 0 || rotate[2] != 0 || scale != 1;
		}

		/** @return the first piece in this one that is called like that, however deep, or null */
		Piece find(String id) {
			for (var piece : pieces) {
				if (piece.id.equals(id)) {
					return piece;
				}
				var found = piece.find(id);
				if (found != null) {
					return found;
				}
			}
			return null;
		}
	}

	/** Their names, in the order of Direction. */
	private static final List<List<String>> FACES = List.of(List.of("uvDown"), List.of("uvUp"), List.of("uvNorth", "uvFront"),
			List.of("uvSouth", "uvBack"), List.of("uvWest", "uvLeft"), List.of("uvEast", "uvRight"));
	/** Nobody nests parts like that, and an endless one would take the stack with it. */
	private static final int DEEPEST = 64;

	/** @param files gives the text of a file that the model names, or null */
	static Shape read(String text, Function<String, String> files) {
		try {
			var json = JsonParser.parseString(text).getAsJsonObject();
			var known = new HashMap<String, JsonObject>();
			var pieces = new ArrayList<Piece>();
			var size = floats(json, "textureSize", 2);
			for (var element : list(json, "models")) {
				var model = whole(element.getAsJsonObject(), known, files);
				if (model.has("id")) {
					known.putIfAbsent(string(model, "id"), model);
				}
				pieces.add(piece(model, size, null, 0));
			}
			return new Shape(string(json, "texture"), json.has("shadowSize") ? json.get("shadowSize").getAsFloat() : -1, pieces);
		} catch (JsonParseException | IllegalStateException | ClassCastException | NumberFormatException
				| UnsupportedOperationException nonsense) {
			throw new Broken(nonsense.getMessage());
		}
	}

	/** Adds what it takes over from another model and from a file. Its own word counts more. */
	private static JsonObject whole(JsonObject model, Map<String, JsonObject> known, Function<String, String> files) {
		var whole = model.deepCopy();
		if (model.has("model")) {
			var file = string(model, "model");
			var text = files.apply(file);
			if (text == null) {
				throw new Broken("There is no " + file);
			}
			add(whole, JsonParser.parseString(text).getAsJsonObject());
		}
		if (model.has("baseId")) {
			var base = known.get(string(model, "baseId"));
			if (base == null) {
				throw new Broken("There is no model before it with the id " + string(model, "baseId"));
			}
			add(whole, base);
		}
		return whole;
	}

	private static void add(JsonObject to, JsonObject from) {
		from.asMap().forEach((name, value) -> {
			if (!to.has(name) && !name.equals("id")) {
				to.add(name, value);
			}
		});
	}

	/**
	 * @param size of the texture, if the piece says nothing else, or null
	 * @param texture likewise
	 */
	private static Piece piece(JsonObject json, float[] size, String texture, int depth) {
		if (depth > DEEPEST) {
			throw new Broken("Parts in parts in parts, and no end");
		}
		var piece = new Piece();
		piece.id = json.has("id") ? string(json, "id") : "";
		piece.part = json.has("part") ? string(json, "part") : "";
		piece.isAttached = json.has("attach") && json.get("attach").getAsBoolean();
		piece.texture = json.has("texture") ? string(json, "texture") : texture;
		var ownSize = json.has("textureSize") ? floats(json, "textureSize", 2) : size;
		readTexture(json, ownSize, piece);
		piece.scale = json.has("scale") ? json.get("scale").getAsFloat() : 1;
		var isInverted = readPlace(json, piece);
		for (var box : list(json, "boxes")) {
			piece.boxes.add(box(box.getAsJsonObject(), isInverted));
		}
		if (json.has("submodel")) {
			piece.pieces.add(piece(json.getAsJsonObject("submodel"), ownSize, piece.texture, depth + 1));
		}
		for (var child : list(json, "submodels")) {
			piece.pieces.add(piece(child.getAsJsonObject(), ownSize, piece.texture, depth + 1));
		}
		for (var animation : list(json, "animations")) {
			animation.getAsJsonObject().asMap().forEach((name, value) -> piece.lines.add(new Line(name.strip(), value.getAsString())));
		}
		return piece;
	}

	private static void readTexture(JsonObject json, float[] size, Piece piece) {
		if (size != null) {
			piece.width = size[0];
			piece.height = size[1];
		}
		// Also refuses numbers that are none
		if (!(piece.width > 0 && piece.height > 0)) {
			throw new Broken("A texture of " + piece.width + " by " + piece.height);
		}
		var mirror = json.has("mirrorTexture") ? string(json, "mirrorTexture") : "";
		piece.mirrorsU = mirror.contains("u");
		piece.mirrorsV = mirror.contains("v");
	}

	/** @return for x, y and z, whether the pack counts to the other side */
	private static boolean[] readPlace(JsonObject json, Piece piece) {
		var invert = json.has("invertAxis") ? string(json, "invertAxis") : "";
		var translate = floats(json, "translate", 3);
		var rotate = floats(json, "rotate", 3);
		var isInverted = new boolean[3];
		for (int i = 0; i < 3; i++) {
			isInverted[i] = invert.indexOf('x' + i) >= 0;
			int sign = isInverted[i] ? -1 : 1;
			piece.translate[i] = translate == null ? 0 : sign * translate[i];
			piece.rotate[i] = rotate == null ? 0 : (float) (sign * rotate[i] * Math.PI / 180);
		}
		return isInverted;
	}

	private static Box box(JsonObject json, boolean[] isInverted) {
		var place = floats(json, "coordinates", 6);
		if (place == null) {
			throw new Broken("A box without coordinates");
		}
		var from = new float[3];
		var size = new float[3];
		for (int i = 0; i < 3; i++) {
			size[i] = place[i + 3];
			from[i] = isInverted[i] ? -place[i] - size[i] : place[i];
		}
		var grow = grow(json);
		var offset = floats(json, "textureOffset", 2);
		return offset == null ? new Box(0, 0, faces(json, isInverted), from, size, grow)
				: new Box(offset[0], offset[1], null, from, size, grow);
	}

	private static float[] grow(JsonObject json) {
		var grow = floats(json, "sizesAdd", 3);
		if (grow == null) {
			grow = new float[3];
			Arrays.fill(grow, json.has("sizeAdd") ? json.get("sizeAdd").getAsFloat() : 0);
		}
		return grow;
	}

	private static float[][] faces(JsonObject json, boolean[] isInverted) {
		var faces = new float[FACES.size()][];
		for (int i = 0; i < faces.length; i++) {
			// Down and up, north and south, west and east are next to each other, and turning an axis around swaps two
			int side = isInverted[Direction.from3DDataValue(i).getAxis().ordinal()] ? i ^ 1 : i;
			for (var name : FACES.get(i)) {
				if (json.has(name)) {
					faces[side] = floats(json, name, 4);
				}
			}
		}
		return faces;
	}

	/** @return null if it is not there, like the others below */
	private static String string(JsonObject json, String name) {
		return json.has(name) ? json.get(name).getAsString() : null;
	}

	private static List<JsonElement> list(JsonObject json, String name) {
		return json.has(name) ? json.getAsJsonArray(name).asList() : List.of();
	}

	private static float[] floats(JsonObject json, String name, int count) {
		if (!json.has(name)) {
			return null;
		}
		JsonArray array = json.getAsJsonArray(name);
		if (array.size() != count) {
			throw new Broken(name + " needs " + count + " numbers and has " + array.size());
		}
		var numbers = new float[count];
		for (int i = 0; i < count; i++) {
			numbers[i] = array.get(i).getAsFloat();
			if (!Float.isFinite(numbers[i])) {
				throw new Broken(name + " needs numbers");
			}
		}
		return numbers;
	}
}
