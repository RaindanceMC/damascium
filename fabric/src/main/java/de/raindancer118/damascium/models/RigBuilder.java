package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

/**
 * Puts what a pack has for a model into a copy of Minecraft's.
 *
 * <p>With a single variant its boxes go right into Minecraft's parts. With several each one gets a part of its own next to them, so that a
 * {@link Rig} can show one and hide the others.
 */
final class RigBuilder {
	final ModelPart root;
	/** For each variant, in the order of {@link Variant#bones}. */
	final ModelPart[][] parts;
	final List<Rig.Group> groups = new ArrayList<>();
	final List<Rig.Painted> painted = new ArrayList<>();
	/** Minecraft hides them in favour of others that the pack does not know. */
	final Set<ModelPart> alwaysThere = new HashSet<>();
	/** Those that have another size from the beginning. */
	final Map<ModelPart, Float> scales = new HashMap<>();
	private final Family family;
	private final Map<String, ModelPart> partsByPath = new HashMap<>();
	private final Map<Bone, ModelPart> partsByBone = new HashMap<>();
	private int nameCount;

	/** @param old as Minecraft made it, which stays as it is */
	RigBuilder(ModelPart old, Family family) {
		this.family = family;
		root = copy(old, "");
		parts = new ModelPart[family.variants.size()][];
		for (int i = 0; i < parts.length; i++) {
			parts[i] = family.variants.get(i).bones.stream().map(this::part).toArray(ModelPart[]::new);
		}
		hideEmpty(root);
	}

	private ModelPart part(Bone bone) {
		var part = bone.piece == null ? partsByPath.get(bone.part) : partsByBone.get(bone);
		// Somebody else changed this model, or the piece is for a part that is not there
		return part == null ? new ModelPart(List.of(), Map.of()) : part;
	}

	private ModelPart copy(ModelPart old, String path) {
		var children = new LinkedHashMap<String, ModelPart>();
		old.children.forEach((name, child) -> children.put(name, copy(child, path.isEmpty() ? name : path + "/" + name)));
		var cubes = new ArrayList<ModelPart.Cube>();
		copyCubes(old, path, cubes, children);
		addPieces(path, cubes, children);
		var part = new ModelPart(List.copyOf(cubes), children);
		part.setInitialPose(old.getInitialPose());
		part.loadPose(old.storePose());
		part.visible = old.visible;
		partsByPath.put(path, part);
		if (family.isAlwaysThere(path)) {
			alwaysThere.add(part);
		}
		return part;
	}

	/** Copies Minecraft's own cubes, for those variants that do not replace them. */
	private void copyCubes(ModelPart old, String path, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
		var owner = family.owner(path);
		var keeping = new HashSet<Integer>();
		for (int i = 0; i < family.variants.size(); i++) {
			if (!family.replaced.get(i).contains(owner)) {
				keeping.add(i);
			}
		}
		if (keeping.size() == family.variants.size()) {
			cubes.addAll(old.cubes);
		} else if (!keeping.isEmpty() && !old.cubes.isEmpty()) {
			addGroup(new ModelPart(old.cubes, Map.of()), keeping, children);
		}
	}

	private void addPieces(String path, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
		for (int i = 0; i < family.variants.size(); i++) {
			var pieces = family.content.get(i).getOrDefault(path, List.of());
			if (family.variants.size() == 1) {
				addPieces(i, pieces, cubes, children);
			} else if (!pieces.isEmpty()) {
				var ownCubes = new ArrayList<ModelPart.Cube>();
				var ownChildren = new LinkedHashMap<String, ModelPart>();
				addPieces(i, pieces, ownCubes, ownChildren);
				addGroup(new ModelPart(ownCubes, ownChildren), Set.of(i), children);
			}
		}
	}

	private void addGroup(ModelPart part, Set<Integer> variants, Map<String, ModelPart> into) {
		if (!isEmpty(part)) {
			into.put(newName(), part);
			groups.add(new Rig.Group(part, variants));
		}
	}

	/** Not one that Minecraft may look for. */
	private String newName() {
		return "damascium_" + nameCount++;
	}

	/** @param pieces that are in no other one */
	private void addPieces(int variant, List<Shape.Piece> pieces, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
		for (var piece : pieces) {
			if (Variant.isApart(piece)) {
				addPiece(variant, piece, children);
				continue;
			}
			var at = piece.translate;
			piece.boxes.forEach(box -> cubes.add(Boxes.cube(box, piece, at[0], at[1], at[2])));
			piece.pieces.forEach(child -> addPiece(variant, child, children));
		}
	}

	/** Makes a part of a piece and of everything in it. */
	private void addPiece(int variant, Shape.Piece piece, Map<String, ModelPart> into) {
		var cubes = new ArrayList<ModelPart.Cube>();
		var children = new LinkedHashMap<String, ModelPart>();
		piece.boxes.forEach(box -> cubes.add(Boxes.cube(box, piece, 0, 0, 0)));
		if (piece.texture != null && !cubes.isEmpty()) {
			var part = new ModelPart(List.copyOf(cubes), Map.of());
			part.skipDraw = true;
			painted.add(new Rig.Painted(variant, family.texture(piece.texture), part));
			children.put(newName(), part);
			cubes.clear();
		}
		piece.pieces.forEach(child -> addPiece(variant, child, children));
		var part = new ModelPart(List.copyOf(cubes), children);
		var bone = piece.bone;
		part.setInitialPose(PartPose.offsetAndRotation(piece.translate[0] + bone.x, piece.translate[1] + bone.y,
				piece.translate[2] + bone.z, piece.rotate[0], piece.rotate[1], piece.rotate[2]));
		part.resetPose();
		if (piece.scale != 1) {
			part.xScale = part.yScale = part.zScale = piece.scale;
			scales.put(part, piece.scale);
		}
		partsByBone.put(bone, part);
		// Many only carry a name
		if (!isEmpty(part)) {
			into.put(newName(), part);
		}
	}

	private static boolean isEmpty(ModelPart part) {
		return part.cubes.isEmpty() && part.children.values().stream().allMatch(RigBuilder::isEmpty);
	}

	/** Saves the way through parts with nothing in them, unless an expression asks whether they are visible. */
	private void hideEmpty(ModelPart part) {
		for (var child : part.children.values()) {
			hideEmpty(child);
		}
		if (isEmpty(part)) {
			part.visible &= isVisibilityUsed(part);
		}
	}

	private boolean isVisibilityUsed(ModelPart part) {
		for (int i = 0; i < parts.length; i++) {
			var variant = family.variants.get(i);
			int at = List.of(parts[i]).indexOf(part);
			if (at >= 0 && variant.uses(variant.bones.get(at), Channel.VISIBLE)) {
				return true;
			}
		}
		return false;
	}
}
