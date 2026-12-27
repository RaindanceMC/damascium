package de.raindancer118.damascium.models;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.animal.parrot.ParrotModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ParrotRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The models that resource packs bring for entities, in the format that OptiFine made up.
 *
 * <p>Everything around the models meets here: Minecraft asks for its parts and gets those of a pack, and tells which entity it is about to
 * draw. After it has moved a model, the pack goes on.
 */
public final class PackModels {
	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");
	/** How Minecraft tints an invisible body for those who may see it. */
	private static final int HINT = 0x26FFFFFF;

	/** Whether the entity that is moved is drawn on a screen like the inventory. */
	static boolean onScreen;
	/** What variables of an entity had before its model was moved again in the same frame. */
	private static double[] kept = {};
	/** For what the pack changes around something that has no shadow, by {@link EntityOffsets}. */
	private static final double[] NOWHERE = new double[EntityOffsets.values().length];

	/** Whether a pack brings any. Everything else here is only asked if so. */
	public static volatile boolean active;

	private static Map<ModelNames.Model, Family> families = Map.of();
	/** Which variables an entity remembers, and what is in them in the beginning. */
	private static Slots memory = new Slots();
	private static double[] firstMemory = {};
	/** The variables that all entities have together. */
	private static double[] shared = {};

	private PackModels() {}

	/** Minecraft bakes its models right after this. */
	public static void load(ResourceManager resources) {
		boolean isWanted = Settings.get().entityModels;
		var executor = Util.backgroundExecutor();
		take(isWanted ? ShapeFiles.read(resources, executor, LOGGER::warn) : Map.of(), executor);
		Mushrooms.forget();
		if (isWanted) {
			Mushrooms.load(resources);
		}
	}

	/** Uses these models from now on. Their classes are made on other threads, the first one who needs one waits for it. */
	static void take(Map<ModelNames.Model, Family> found, Executor executor) {
		active = false;
		families = found;
		Memory.generation++;
		memory = new Slots();
		var forAll = new Slots();
		var variants = found.values().stream().flatMap(family -> family.variants.stream()).toList();
		variants.forEach(variant -> variant.register(memory, forAll));
		firstMemory = Arrays.copyOf(memory.first, memory.count());
		shared = new double[forAll.count()];
		var own = memory;
		variants.forEach(variant -> variant.weave(own, forAll, executor));
		active = !found.isEmpty();
	}

	/** @return Minecraft's part, or one with what the pack has for it */
	public static ModelPart bake(ModelLayerLocation layer, ModelPart root) {
		var model = ModelNames.of(layer, false);
		var family = model == null ? null : families.get(model);
		if (family == null) {
			return root;
		}
		var rig = new Rig(root, family);
		if (rig.isLively()) {
			rig.root.getAllParts().forEach(part -> ((Rig.Holder) (Object) part).damascium$belong(rig));
		}
		return rig.root;
	}

	/** A new frame begins. */
	public static void begin(Minecraft game) {
		EntityMoment.begin(game);
	}

	private static Rig rig(Model<?> model) {
		var rig = active ? ((Rig.Holder) (Object) model.root()).damascium$rig() : null;
		// The hand of the player is drawn alone, without the rest of the model
		return rig == null || !rig.isCurrent() || model instanceof Model.Simple && model.root() != rig.root ? null : rig;
	}

	private static Entity entity(Object state) {
		return state instanceof Subject subject ? subject.damascium$entity() : null;
	}

	/** @return null for blocks */
	private static Memory memory(Entity entity) {
		return entity == null ? null : Memory.of(entity, memory);
	}

	/**
	 * Goes on where Minecraft stopped when it moved a model.
	 *
	 * @param state what Minecraft knows about the entity or the block
	 */
	public static void move(Model<?> model, Object state) {
		var rig = rig(model);
		if (rig == null) {
			return;
		}
		if (model instanceof Model.Simple) {
			model.resetPose();
		}
		var entity = entity(state);
		var memory = memory(entity);
		note(entity, state);
		EntityMoment.memory = memory;
		rig.choose(entity, memory);
		if (memory == null) {
			rig.move(NOWHERE);
		} else {
			move(rig, memory);
		}
		EntityMoment.entity = null;
		EntityMoment.memory = null;
		if (model instanceof PaintedModel<?> painted) {
			rig.leaveOnly(painted.texture);
		}
	}

	private static void note(Entity entity, Object state) {
		onScreen = state instanceof Subject subject && subject.damascium$isOnScreen();
		EntityMoment.onShoulder = state instanceof ParrotRenderState parrot && parrot.pose == ParrotModel.Pose.ON_SHOULDER;
		switch (state) {
			case LivingEntityRenderState living -> EntityMoment.set(entity, living.walkAnimationPos, living.walkAnimationSpeed,
					living.ageInTicks, living.yRot, living.xRot,
					entity instanceof LivingEntity one ? one.getSwingAnimation(Math.clamp(living.ageInTicks - one.tickCount, 0, 1)) : 0);
			case EntityRenderState other -> EntityMoment.set(entity, 0, 0, other.ageInTicks, 0, 0, 0);
			case SkullModelBase.State skull -> EntityMoment.set(null, skull.animationPos, 0, 0, skull.yRot, skull.xRot, 0);
			case null, default -> EntityMoment.set(null, 0, 0, 0, 0, 0, 0);
		}
	}

	private static void move(Rig rig, Memory memory) {
		int frame = EntityMoment.frame;
		var beginning = memory.beginning(rig, frame);
		if (beginning != null) {
			var slots = rig.slots();
			if (kept.length < slots.length) {
				kept = new double[slots.length];
			}
			for (int i = 0; i < slots.length; i++) {
				kept[i] = memory.values[slots[i]];
				memory.values[slots[i]] = beginning[i];
			}
			System.arraycopy(memory.around, 0, NOWHERE, 0, NOWHERE.length);
			rig.move(NOWHERE);
			for (int i = 0; i < slots.length; i++) {
				memory.values[slots[i]] = kept[i];
			}
			return;
		}
		if (memory.frame != frame) {
			memory.frame = frame;
			Arrays.fill(memory.around, 0);
			memory.around[EntityOffsets.SHADOW_SIZE.ordinal()] = memory.shadowBefore = memory.usualShadow;
			memory.around[EntityOffsets.SHADOW_OPACITY.ordinal()] = memory.usualOpacity;
			memory.changesAround = null;
		}
		rig.move(memory.around);
		if (rig.changesAround()) {
			memory.changesAround = rig;
		}
	}

	/** Has to follow each {@link #move} when the model is drawn. */
	public static void finish(Model<?> model) {
		if (model instanceof PaintedModel<?>) {
			((Rig.Holder) (Object) model.root()).damascium$rig().restore();
		}
	}

	/** @return the texture that the pack wants for the whole model */
	public static Identifier texture(Model<?> model, EntityRenderState state, Identifier usual) {
		var rig = rig(model);
		if (rig == null) {
			return usual;
		}
		rig.choose(entity(state), memory(entity(state)));
		var texture = rig.texture();
		return texture == null ? usual : texture;
	}

	/**
	 * Adds what has another texture than the rest.
	 *
	 * @param isVisible whether the body is there, and not only a hint of it or its outline
	 */
	public static <S extends LivingEntityRenderState> void paint(Model<? super S> model, S state, boolean isVisible, PoseStack pose,
			SubmitNodeCollector collector) {
		var rig = rig(model);
		if (rig == null) {
			return;
		}
		rig.choose(entity(state), memory(entity(state)));
		for (var texture : rig.paintedTextures()) {
			collector.submitModel(rig.painted(model, texture), state, pose, type(model, texture, isVisible, !state.isInvisibleToPlayer),
					state.lightCoords, LivingEntityRenderer.getOverlayCoords(state, 0), isVisible ? -1 : HINT, null, state.outlineColor);
		}
	}

	/** @param isHinted whether the player may know about an invisible body */
	static RenderType type(Model<?> model, Identifier texture, boolean isVisible, boolean isHinted) {
		return isVisible ? model.renderType(texture)
				: isHinted ? RenderTypes.entityTranslucentCull(texture) : RenderTypes.outline(texture);
	}

	/** @return the variables that entities remember */
	static Slots memory() {
		return memory;
	}

	static double[] firstMemory() {
		return firstMemory;
	}

	static double[] shared() {
		return shared;
	}

	/** @return what an entity remembers if its model changed something around it, or null */
	private static Memory changed(EntityRenderState state) {
		var entity = active ? entity(state) : null;
		var memory = entity == null ? null : Memory.known(entity);
		return memory == null || memory.changesAround == null || !memory.changesAround.isCurrent() ? null : memory;
	}

	/**
	 * An animation counts more than the size in the file of the model, and that more than Minecraft's. Minecraft makes the shadow before it
	 * moves the model, so this is what the model said in the frame before.
	 * @param renderer what the renderer has for all entities of the kind, before the age and the scale of this one
	 */
	public static float shadowSize(EntityRenderState state, float usual, float renderer) {
		var entity = active ? entity(state) : null;
		var known = entity == null ? null : Memory.known(entity);
		if (known != null) {
			known.usualShadow = usual;
		}
		var memory = changed(state);
		if (memory == null) {
			return usual;
		}
		double wanted = memory.around[EntityOffsets.SHADOW_SIZE.ordinal()];
		if (wanted != memory.shadowBefore) {
			return (float) wanted;
		}
		float ofFile = memory.changesAround.shadow();
		return ofFile >= 0 && renderer > 0 ? ofFile * usual / renderer : usual;
	}

	public static float shadowOpacity(EntityRenderState state, float usual) {
		var memory = changed(state);
		if (memory == null) {
			return usual;
		}
		memory.usualOpacity = usual;
		return (float) memory.around[EntityOffsets.SHADOW_OPACITY.ordinal()];
	}

	/** @param way 1 to go where the pack wants the shadow, -1 to come back */
	public static void shiftShadow(EntityRenderState state, PoseStack pose, int way) {
		var memory = changed(state);
		if (memory != null) {
			pose.translate(way * memory.around[EntityOffsets.SHADOW_OFFSET_X.ordinal()], 0,
					way * memory.around[EntityOffsets.SHADOW_OFFSET_Z.ordinal()]);
		}
	}

	public static Vec3 leash(EntityRenderState state, Vec3 usual) {
		var memory = changed(state);
		return memory == null ? usual
				: usual.add(memory.around[EntityOffsets.LEASH_OFFSET_X.ordinal()], memory.around[EntityOffsets.LEASH_OFFSET_Y.ordinal()],
						memory.around[EntityOffsets.LEASH_OFFSET_Z.ordinal()]);
	}
}
