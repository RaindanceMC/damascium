package de.raindancer118.damascium.models;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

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
	record Painted(int variant, ResourceLocation texture, ModelPart part) {}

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
	private final List<List<ResourceLocation>> paintedTextures;
	private final ModelPart[] allParts;
	/** For each of {@link #allParts}, whether its boxes were left out before {@link #drawPainted}. */
	private final boolean[] wasSkipped;
	private final ModelPart[] alwaysThere;
	/** Minecraft gives some models their first pose back in every frame, and knows nothing of sizes there. */
	private final Map<ModelPart, Float> scales;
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
		scales = builder.scales;
		written = Arrays.stream(parts).map(Rig::nothingWritten).toArray(float[][]::new);
		show(0);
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

	private List<ResourceLocation> paintedTextures(int variant) {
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

	/** @return whether there is more to do than to draw it */
	boolean isLively() {
		return parts.length > 1 || alwaysThere.length > 0 || !scales.isEmpty() || !painted.isEmpty() || shadow() >= 0 || texture() != null
				|| !family.variants.getFirst().program.results.isEmpty();
	}

	/**
	 * Moves everything for the entity in {@link EntityMoment}.
	 * @param around by {@link EntityOffsets}, which the pack may change as well
	 */
	void move(double[] around) {
		var memory = EntityMoment.memory;
		if (memory != null) {
			show(family.choose(EntityMoment.entity, memory));
			EntityMoment.rule = memory.rule;
		} else {
			EntityMoment.rule = 0;
		}
		for (var part : alwaysThere) {
			part.visible = true;
		}
		if (!scales.isEmpty()) {
			scales.forEach((part, scale) -> part.xScale = part.yScale = part.zScale = scale);
		}
		var chosen = family.variants.get(variant);
		chosen.motion().run(parts[variant], written[variant], memory == null ? family.blankMemory() : memory.values, PackModels.shared(),
				around,
				chosen.scratch);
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

	/**
	 * Draws what has a texture of its own. Each time the whole model is drawn, but only the boxes with that texture are left in it.
	 *
	 * @param types how to draw with a texture
	 */
	void drawPainted(Model model, Function<ResourceLocation, RenderType> types, PoseStack pose, MultiBufferSource buffers, int light,
			int overlay, int color) {
		var textures = paintedTextures.get(variant);
		if (textures.isEmpty()) {
			return;
		}
		for (int i = 0; i < allParts.length; i++) {
			wasSkipped[i] = allParts[i].skipDraw;
			allParts[i].skipDraw = true;
		}
		for (var texture : textures) {
			for (var one : painted) {
				one.part.skipDraw = one.variant != variant || !one.texture.equals(texture);
			}
			model.renderToBuffer(pose, buffers.getBuffer(types.apply(texture)), light, overlay, color);
		}
		for (int i = 0; i < allParts.length; i++) {
			allParts[i].skipDraw = wasSkipped[i];
		}
	}
}
