package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * One of Minecraft's models with the parts of a pack in it. All of it is made of Minecraft's own parts and cubes, so whoever draws models
 * draws this one, and what looks for an arm to put something into finds it. Several variants are all in there, with only one of them
 * visible.
 */
public final class Rig {
	/** A part or a model. */
	public interface Holder {
		/** @return null for one that no pack changed */
		Rig damascium$rig();

		void damascium$belong(Rig rig);
	}

	/** Boxes with a texture of their own. They are drawn after everything else. */
	record Painted(int variant, Identifier texture, ModelPart part) {}

	/** Parts that are there for some of the variants. */
	record Group(ModelPart part, Set<Integer> variants) {}

	final ModelPart root;
	private final Family family;
	/** For each variant, what its {@link Motion} moves and what it wrote the last time. */
	private final ModelPart[][] parts;
	private final float[][] written;
	private final List<Group> groups;
	private final List<Painted> painted;
	/** For each variant, the textures in {@link #painted}. */
	private final List<List<Identifier>> paintedTextures;
	private final ModelPart[] allParts;
	/** For each of {@link #allParts}, whether its boxes were left out before {@link #leaveOnly}. */
	private final boolean[] wasSkipped;
	private final ModelPart[] alwaysThere;
	/** The variables in the {@link Memory} of an entity that count for it. */
	private final int[] slots;
	/** Those with {@link #painted}, made when they are first drawn. */
	private final List<PaintedModel<?>> paintedModels = new ArrayList<>();
	/** Renderers still draw their old models while packs are loaded. */
	private final int madeIn = Memory.generation;
	/** The visible one, -1 before the first. */
	private int variant = -1;

	/** @param old as Minecraft made it, which stays as it is */
	Rig(ModelPart old, Family family) {
		this.family = family;
		var builder = new RigBuilder(old, family);
		root = builder.root;
		parts = builder.parts;
		groups = builder.groups;
		painted = builder.painted;
		paintedTextures = IntStream.range(0, parts.length).mapToObj(this::paintedTextures).toList();
		allParts = root.getAllParts().toArray(ModelPart[]::new);
		wasSkipped = new boolean[allParts.length];
		alwaysThere = builder.alwaysThere.toArray(ModelPart[]::new);
		builder.scales.forEach((part, scale) -> part.setInitialPose(part.getInitialPose().withScale(scale)));
		slots = family.variants.stream().flatMapToInt(Rig::slots).distinct().toArray();
		written = Arrays.stream(parts).map(Rig::nothingWritten).toArray(float[][]::new);
		show(0);
	}

	private static IntStream slots(Variant variant) {
		return variant.program.loaded.stream()
				.map(place -> place.kind() == Place.Kind.PART ? Wiring.name(variant.name, place) : place.name())
				.map(PackModels.memory()::get).filter(Objects::nonNull).mapToInt(Integer::intValue);
	}

	/** See {@link Motion#run}. Nothing equals a number that is none, so all that is there counts as Minecraft's. */
	private static float[] nothingWritten(ModelPart[] parts) {
		int half = parts.length * Channel.COUNT;
		var written = new float[2 * half];
		Arrays.fill(written, 0, half, Float.NaN);
		for (int i = 0; i < parts.length; i++) {
			for (var channel : Channel.values()) {
				written[half + i * Channel.COUNT + channel.ordinal()] = channel.get(parts[i]);
			}
		}
		return written;
	}

	private List<Identifier> paintedTextures(int variant) {
		return painted.stream().filter(one -> one.variant == variant).map(Painted::texture).distinct().toList();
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

	float[] written(int variant) {
		return written[variant];
	}

	/** @return false for one of the packs before */
	boolean isCurrent() {
		return madeIn == Memory.generation;
	}

	int[] slots() {
		return slots;
	}

	/** @return whether there is more to do than to draw it */
	boolean isLively() {
		return parts.length > 1 || alwaysThere.length > 0 || !painted.isEmpty() || shadow() >= 0 || texture() != null
				|| !family.variants.getFirst().program.results.isEmpty();
	}

	/**
	 * Shows what the entity looks like.
	 *
	 * @param entity null for blocks
	 */
	void choose(Entity entity, Memory memory) {
		if (memory != null) {
			show(family.choose(entity, memory));
			EntityMoment.rule = memory.rule;
		} else {
			EntityMoment.rule = 0;
		}
	}

	/**
	 * Moves everything for the entity in {@link EntityMoment}.
	 * @param around by {@link EntityOffsets}, which the pack may change as well
	 */
	void move(double[] around) {
		for (var part : alwaysThere) {
			part.visible = true;
		}
		// Minecraft has just put all parts back where they belong, so whatever is there now is from this frame
		var before = written[variant];
		for (int i = 0; i < before.length / 2; i++) {
			if (i % Channel.COUNT < Channel.VISIBLE.ordinal()) {
				before[i] = Float.NaN;
			}
		}
		var memory = EntityMoment.memory;
		var chosen = family.variants.get(variant);
		chosen.motion().run(parts[variant], before, memory == null ? family.blankMemory() : memory.values, PackModels.shared(), around,
				chosen.scratch);
	}

	/** @return what the pack draws the whole model with, or null */
	Identifier texture() {
		return family.textures.get(variant);
	}

	/** @return the shadow in blocks, or negative for the usual one */
	float shadow() {
		return family.variants.get(variant).shape.shadow();
	}

	boolean changesAround() {
		return family.changesAround;
	}

	/** @return the textures that some boxes have for themselves */
	List<Identifier> paintedTextures() {
		return paintedTextures.get(variant);
	}

	/** @param model of this rig, which draws the boxes with that texture */
	<S> Model<S> painted(Model<? super S> model, Identifier texture) {
		for (var known : paintedModels) {
			if (known.isOf(model, texture)) {
				@SuppressWarnings("unchecked")
				var same = (Model<S>) known;
				return same;
			}
		}
		var added = new PaintedModel<S>(model, texture);
		paintedModels.add(added);
		return added;
	}

	/** Leaves out all boxes but those with this texture, until {@link #restore}. */
	void leaveOnly(Identifier texture) {
		for (int i = 0; i < allParts.length; i++) {
			wasSkipped[i] = allParts[i].skipDraw;
			allParts[i].skipDraw = true;
		}
		for (var one : painted) {
			one.part.skipDraw = one.variant != variant || !one.texture.equals(texture);
		}
	}

	void restore() {
		for (int i = 0; i < allParts.length; i++) {
			allParts[i].skipDraw = wasSkipped[i];
		}
	}
}
