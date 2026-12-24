package de.raindancer118.damascium.models;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

/**
 * One of Minecraft's models with the parts of a pack in it. All of it is made of Minecraft's own parts and cubes, so whoever draws models
 * draws this one,
 * and what looks for an arm to put something into finds it. Several variants are all in there, with only one of them visible.
 */
public final class Rig {
	/** A part or a model */
	public interface Holder {
		/** @return null for one that no pack changed */
		Rig damascium$rig();

		void damascium$belong(Rig rig);
	}

	/** Boxes with a texture of their own. They are drawn after everything else. */
	private record Painted(int variant, ResourceLocation texture, ModelPart part) {}

	/** Parts that are there for some of the variants */
	private record Group(ModelPart part, Set<Integer> variants) {}

	final ModelPart root;
	private final Family family;
	private final ModelPart[][] parts;
	private final float[][] left;
	private final List<Group> groups = new ArrayList<>();
	private final List<Painted> painted = new ArrayList<>();
	/** Minecraft hides them in favour of others that the pack does not know. */
	private final Set<ModelPart> alwaysThere = new HashSet<>();
	private final ModelPart[] shown;
	/** Minecraft gives some models their first pose back in every frame, and knows nothing of sizes there. */
	private final Map<ModelPart, Float> scaled = new HashMap<>();
	private final Map<Bone, ModelPart> made = new HashMap<>();
	private final Map<String, ModelPart> places = new HashMap<>();
	private int variant = -1;
	private int count;

	/** @param old as Minecraft made it, which stays as it is */
	Rig(ModelPart old, Family family) {
		this.family = family;
		root = copy(old, "");
		int variants = family.variants.size();
		parts = new ModelPart[variants][];
		left = new float[variants][];
		for (int i = 0; i < variants; i++) {
			var bones = family.variants.get(i).bones;
			parts[i] = bones.stream().map(this::part).toArray(ModelPart[]::new);
			left[i] = left(parts[i]);
		}
		shown = alwaysThere.toArray(ModelPart[]::new);
		hideEmpty(root);
		show(0);
	}

	private ModelPart part(Bone bone) {
		var part = bone.piece == null ? places.get(bone.part) : made.get(bone);
		// Somebody else changed this model, or the piece is for a part that is not there
		return part == null ? new ModelPart(List.of(), Map.of()) : part;
	}

	/** See {@link Motion}. Nothing is written yet, and nothing equals that. */
	private static float[] left(ModelPart[] parts) {
		int half = parts.length * Channel.values().length;
		var left = new float[2 * half];
		Arrays.fill(left, 0, half, Float.NaN);
		for (int i = 0; i < parts.length; i++) {
			for (var channel : Channel.values()) {
				left[half + i * Channel.values().length + channel.ordinal()] = channel.get(parts[i]);
			}
		}
		return left;
	}

	private ModelPart copy(ModelPart old, String path) {
		var children = new LinkedHashMap<String, ModelPart>();
		old.children.forEach((name, child) -> children.put(name, copy(child, path.isEmpty() ? name : path + "/" + name)));
		var cubes = new ArrayList<ModelPart.Cube>();
		var owner = family.owner(path);
		var without = new HashSet<Integer>();
		var with = new HashSet<Integer>();
		for (int i = 0; i < family.variants.size(); i++) {
			(family.replaced.get(i).contains(owner) ? without : with).add(i);
		}
		if (without.isEmpty()) {
			cubes.addAll(old.cubes);
		} else if (!with.isEmpty() && !old.cubes.isEmpty()) {
			group(new ModelPart(old.cubes, Map.of()), with, children);
		}
		for (int i = 0; i < family.variants.size(); i++) {
			var pieces = family.content.get(i).getOrDefault(path, List.of());
			if (family.variants.size() == 1) {
				add(i, pieces, cubes, children);
			} else if (!pieces.isEmpty()) {
				var own = new ArrayList<ModelPart.Cube>();
				var ownChildren = new LinkedHashMap<String, ModelPart>();
				add(i, pieces, own, ownChildren);
				group(new ModelPart(own, ownChildren), Set.of(i), children);
			}
		}
		var part = new ModelPart(List.copyOf(cubes), children);
		part.setInitialPose(old.getInitialPose());
		part.loadPose(old.storePose());
		part.visible = old.visible;
		places.put(path, part);
		if (family.isAlwaysThere(path)) {
			alwaysThere.add(part);
		}
		return part;
	}

	private void group(ModelPart part, Set<Integer> variants, Map<String, ModelPart> into) {
		if (!isEmpty(part)) {
			into.put(name(), part);
			groups.add(new Group(part, variants));
		}
	}

	/** Not one that Minecraft may look for */
	private String name() {
		return "damascium_" + count++;
	}

	/** Pieces that are in no other one */
	private void add(int variant, List<Shape.Piece> pieces, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
		for (var piece : pieces) {
			if (Variant.isApart(piece)) {
				add(variant, piece, children);
				continue;
			}
			var at = piece.translate;
			piece.boxes.forEach(box -> cubes.add(Boxes.cube(box, piece, at[0], at[1], at[2])));
			piece.pieces.forEach(child -> add(variant, child, children));
		}
	}

	private void add(int variant, Shape.Piece piece, Map<String, ModelPart> into) {
		var cubes = new ArrayList<ModelPart.Cube>();
		var children = new LinkedHashMap<String, ModelPart>();
		piece.boxes.forEach(box -> cubes.add(Boxes.cube(box, piece, 0, 0, 0)));
		if (piece.texture != null && !cubes.isEmpty()) {
			var part = new ModelPart(List.copyOf(cubes), Map.of());
			part.skipDraw = true;
			painted.add(new Painted(variant, family.texture(piece.texture), part));
			children.put(name(), part);
			cubes.clear();
		}
		piece.pieces.forEach(child -> add(variant, child, children));
		var part = new ModelPart(List.copyOf(cubes), children);
		var bone = piece.bone;
		part.setInitialPose(PartPose.offsetAndRotation(piece.translate[0] + bone.x, piece.translate[1] + bone.y,
				piece.translate[2] + bone.z, piece.rotate[0], piece.rotate[1], piece.rotate[2]));
		part.resetPose();
		if (piece.scale != 1) {
			part.xScale = part.yScale = part.zScale = piece.scale;
			scaled.put(part, piece.scale);
		}
		made.put(bone, part);
		// Many only carry a name
		if (!isEmpty(part)) {
			into.put(name(), part);
		}
	}

	private static boolean isEmpty(ModelPart part) {
		return part.cubes.isEmpty() && part.children.values().stream().allMatch(Rig::isEmpty);
	}

	/** Saves the way through parts with nothing in them. */
	private void hideEmpty(ModelPart part) {
		for (var child : part.children.values()) {
			hideEmpty(child);
		}
		if (isEmpty(part)) {
			boolean isMinded = false;
			for (int i = 0; i < parts.length; i++) {
				int at = List.of(parts[i]).indexOf(part);
				isMinded |= at >= 0 && family.variants.get(i).minds(family.variants.get(i).bones.get(at), Channel.VISIBLE);
			}
			part.visible &= isMinded;
		}
	}

	private void show(int variant) {
		if (this.variant != variant) {
			this.variant = variant;
			for (var group : groups) {
				group.part.visible = group.variants.contains(variant);
			}
		}
	}

	ModelPart[] parts(int variant) {
		return parts[variant];
	}

	float[] left(int variant) {
		return left[variant];
	}

	/** @return whether there is more to do than to draw it */
	boolean isLively() {
		return parts.length > 1 || shown.length > 0 || !scaled.isEmpty() || !painted.isEmpty() || shadow() >= 0 || texture() != null
				|| !family.variants.getFirst().program.results.isEmpty();
	}

	/** Moves everything for the entity in {@link EntityMoment}. */
	void move(double[] around) {
		if (EntityMoment.memory != null) {
			show(family.choose(EntityMoment.entity, EntityMoment.memory));
			EntityMoment.rule = EntityMoment.memory.rule;
		} else {
			EntityMoment.rule = 0;
		}
		for (var part : shown) {
			part.visible = true;
		}
		if (!scaled.isEmpty()) {
			scaled.forEach((part, scale) -> part.xScale = part.yScale = part.zScale = scale);
		}
		var chosen = family.variants.get(variant);
		chosen.motion().run(parts[variant], left[variant], EntityMoment.memory == null ? family.nobody() : EntityMoment.memory.values,
				Shapes.shared(), around, chosen.room);
	}

	/** @return what the pack draws the whole model with, or null */
	ResourceLocation texture() {
		return family.textures.get(variant);
	}

	/** @return the shadow in blocks, or negative for the usual one */
	float shadow() {
		return family.variants.get(variant).shape.shadow();
	}

	boolean changesAround() {
		return family.changesAround;
	}

	/** Draws what has a texture of its own. */
	void drawPainted(Model model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int color) {
		if (painted.isEmpty()) {
			return;
		}
		var all = root.getAllParts().toList();
		var skipped = all.stream().map(part -> part.skipDraw).toList();
		all.forEach(part -> part.skipDraw = true);
		for (var texture : painted.stream().filter(one -> one.variant == variant).map(Painted::texture).distinct().toList()) {
			painted.forEach(one -> one.part.skipDraw = one.variant != variant || !one.texture.equals(texture));
			model.renderToBuffer(pose, buffers.getBuffer(model.renderType(texture)), light, overlay, color);
		}
		for (int i = 0; i < all.size(); i++) {
			all.get(i).skipDraw = skipped.get(i);
		}
	}
}
