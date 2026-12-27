package de.raindancer118.damascium.models;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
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
	/** No offsets at all. */
	private static final double[] USUAL = new double[EntityOffsets.values().length];
	/** What the pack changes around the entity that is drawn, by {@link EntityOffsets}. */
	private static final double[] AROUND = new double[EntityOffsets.values().length];

	/** Whether a pack brings any. Everything else here is only asked if so. */
	public static boolean active;
	/** Whether heads on the ground look different from one frame to the next. */
	public static boolean headsMove;
	/**
	 * Whether a block is going to be drawn with the model that is baked. Entities share some of theirs with blocks, but packs have
	 * different names for them.
	 */
	public static boolean forBlock;

	private static Map<ModelNames.Model, Family> families = Map.of();
	/** Which variables an entity remembers, and what is in them in the beginning. */
	private static Slots memory = new Slots();
	private static double[] firstMemory = {};
	/** The variables that all entities have together. */
	private static double[] shared = {};

	/** The entity that is drawn. */
	private static Entity current;
	/** The shadow that Minecraft has for it, in blocks. */
	private static float usualShadow;
	/** The model that said something about {@link #AROUND}, or null. */
	private static Rig changesAround;
	/** The model that Minecraft is moving right now, null if no pack changed it. */
	private static Rig noted;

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
		StaticBlockEntities.invalidate();
	}

	/** Lets everybody make their models anew, like when resource packs change, but without all the rest of that. */
	public static void reload(Minecraft game) {
		var resources = game.getResourceManager();
		game.getEntityModels().onResourceManagerReload(resources);
		game.getItemRenderer().blockEntityRenderer.onResourceManagerReload(resources);
		game.getBlockEntityRenderDispatcher().onResourceManagerReload(resources);
		game.getEntityRenderDispatcher().onResourceManagerReload(resources);
	}

	/** Uses these models from now on. Their classes are made on other threads, the first one who needs one waits for it. */
	static void take(Map<ModelNames.Model, Family> found, Executor executor) {
		families = found;
		active = !found.isEmpty();
		headsMove = found.entrySet().stream().anyMatch(entry -> entry.getKey().names().getFirst().startsWith("head_")
				&& entry.getValue().variants.stream().anyMatch(Variant::isRestless));
		changesAround = null;
		Memory.generation++;
		memory = new Slots();
		var forAll = new Slots();
		var variants = found.values().stream().flatMap(family -> family.variants.stream()).toList();
		variants.forEach(variant -> variant.register(memory, forAll));
		firstMemory = Arrays.copyOf(memory.first, memory.count());
		shared = new double[forAll.count()];
		var own = memory;
		variants.forEach(variant -> variant.weave(own, forAll, executor));
	}

	/** @return Minecraft's part, or one with what the pack has for it */
	public static ModelPart bake(ModelLayerLocation layer, ModelPart root) {
		var model = ModelNames.of(layer, forBlock);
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

	/** @return the rig that a model is made of, or null if nothing about it ever changes */
	public static Rig find(Model model) {
		for (Class<?> type = model.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (var field : type.getDeclaredFields()) {
				var rig = field.getType() == ModelPart.class ? rig(field, model) : null;
				if (rig != null) {
					return rig;
				}
			}
		}
		return null;
	}

	/** @param field of the model, with one of its parts */
	private static Rig rig(Field field, Model model) {
		try {
			field.setAccessible(true);
			var part = (Rig.Holder) field.get(model);
			return part == null ? null : part.damascium$rig();
		} catch (IllegalAccessException | RuntimeException locked) {
			// Then another field may tell
			return null;
		}
	}

	/** A new frame begins. */
	public static void begin(Minecraft game) {
		EntityMoment.begin(game);
	}

	/** An entity is about to be drawn. */
	public static void enter(Entity entity, float shadowSize, float shadowOpacity) {
		System.arraycopy(USUAL, 0, AROUND, 0, AROUND.length);
		AROUND[EntityOffsets.SHADOW_SIZE.ordinal()] = shadowSize;
		AROUND[EntityOffsets.SHADOW_OPACITY.ordinal()] = shadowOpacity;
		usualShadow = shadowSize;
		current = entity;
		changesAround = null;
	}

	private static Rig rig(Model model) {
		return active ? ((Rig.Holder) model).damascium$rig() : null;
	}

	/** Remembers what Minecraft is about to move a model with. */
	public static void note(Model model, Entity entity, float limbSwing, float limbSpeed, float age, float headYaw, float headPitch) {
		noted = rig(model);
		if (noted != null) {
			EntityMoment.set(entity, limbSwing, limbSpeed, age, headYaw, headPitch,
					model instanceof EntityModel<?> living ? living.attackTime : 0);
		}
	}

	/** Goes on where Minecraft stopped. */
	public static void moveNoted() {
		var rig = noted;
		if (rig == null) {
			return;
		}
		noted = null;
		EntityMoment.memory = EntityMoment.entity == null ? null : Memory.of(EntityMoment.entity, memory);
		rig.move(AROUND);
		if (rig.changesAround()) {
			changesAround = rig;
		}
		EntityMoment.entity = null;
		EntityMoment.memory = null;
	}

	/** For models that Minecraft has moved already. */
	public static void move(Model model, Entity entity, float limbSwing, float limbSpeed, float age, float headYaw, float headPitch) {
		note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		moveNoted();
	}

	/** Parrots that sit there are no entities, so the player remembers for them. */
	public static void moveOnShoulder(Model model, float limbSwing, float limbSpeed, float age, float headYaw, float headPitch) {
		EntityMoment.onShoulder = true;
		move(model, current, limbSwing, limbSpeed, age, headYaw, headPitch);
		EntityMoment.onShoulder = false;
	}

	/** @return the texture that the pack wants for the whole model */
	public static ResourceLocation texture(Model model, ResourceLocation usual) {
		var rig = rig(model);
		var texture = rig == null ? null : rig.texture();
		return texture == null ? usual : texture;
	}

	/**
	 * Adds what has another texture than the rest.
	 *
	 * @param isVisible whether the body is there, and not only a hint of it or its outline
	 */
	public static void paint(Model model, LivingEntity entity, boolean isVisible, PoseStack pose, MultiBufferSource buffers, int light) {
		var rig = rig(model);
		if (rig != null) {
			boolean isHinted = !isVisible && !entity.isInvisibleTo(Minecraft.getInstance().player);
			rig.drawPainted(model, texture -> type(model, texture, isVisible, isHinted), pose, buffers, light,
					LivingEntityRenderer.getOverlayCoords(entity, 0), isVisible ? -1 : HINT);
		}
	}

	/** @param isHinted whether the player may know about an invisible body */
	static RenderType type(Model model, ResourceLocation texture, boolean isVisible, boolean isHinted) {
		return isVisible ? model.renderType(texture)
				: isHinted ? RenderType.itemEntityTranslucentCull(texture) : RenderType.outline(texture);
	}

	static double[] firstMemory() {
		return firstMemory;
	}

	static double[] shared() {
		return shared;
	}

	/**
	 * An animation counts more than the size in the file of the model, and that more than Minecraft's.
	 * @param renderer what the renderer has for all entities of the kind, before the age and the scale of this one
	 */
	public static float shadowSize(float usual, float renderer) {
		if (changesAround == null) {
			return usual;
		}
		double wanted = AROUND[EntityOffsets.SHADOW_SIZE.ordinal()];
		if (wanted != usualShadow) {
			return (float) wanted;
		}
		return changesAround.shadow() >= 0 && renderer > 0 ? changesAround.shadow() * usual / renderer : usual;
	}

	public static float shadowOpacity(float usual) {
		return changesAround == null ? usual : (float) AROUND[EntityOffsets.SHADOW_OPACITY.ordinal()];
	}

	/** @param way 1 to go where the pack wants the shadow, -1 to come back */
	public static void shiftShadow(PoseStack pose, int way) {
		if (changesAround != null) {
			pose.translate(way * AROUND[EntityOffsets.SHADOW_OFFSET_X.ordinal()], 0, way * AROUND[EntityOffsets.SHADOW_OFFSET_Z.ordinal()]);
		}
	}

	public static Vec3 leash(Vec3 usual) {
		return changesAround == null ? usual
				: usual.add(AROUND[EntityOffsets.LEASH_OFFSET_X.ordinal()], AROUND[EntityOffsets.LEASH_OFFSET_Y.ordinal()],
						AROUND[EntityOffsets.LEASH_OFFSET_Z.ordinal()]);
	}
}
