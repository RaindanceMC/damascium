package de.raindancer118.damascium.models;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The models that resource packs bring for entities, in the format that OptiFine made up. */
public final class Shapes {
	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");
	private static final List<String> FOLDERS = List.of("optifine/cem/", "emf/cem/");
	private static final Pattern NUMBERED = Pattern.compile("(.*?)([2-9]|[1-9]\\d{1,4})");
	private static final double[] USUAL = new double[EntityOffsets.values().length];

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
	private static Slots memory = new Slots();
	private static double[] firstMemory = {};
	private static double[] shared = {};
	/** Of the entity that is drawn */
	private static final double[] AROUND = new double[EntityOffsets.values().length];
	private static Entity current;
	private static float usualSize;
	/** The model that said something about it, or null */
	private static Rig changesAround;
	private static Rig noted;

	private Shapes() {}

	/** Minecraft bakes its models right after this. */
	public static void load(ResourceManager resources) {
		boolean isWanted = Settings.get().entityModels;
		take(isWanted ? read(resources, Util.backgroundExecutor(), LOGGER::warn) : Map.of(), Util.backgroundExecutor());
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

	/** @param complain about files that cannot be read, once for each */
	static Map<ModelNames.Model, Family> read(ResourceManager resources, Executor executor, Consumer<String> complain) {
		var files = new HashMap<String, Map<Integer, ResourceLocation>>();
		// What is in the first folder counts more
		for (var folder : FOLDERS.reversed()) {
			var here = new HashMap<String, Map<Integer, ResourceLocation>>();
			for (var file : resources.listResources(folder.substring(0, folder.length() - 1),
					path -> path.getNamespace().equals("minecraft") && path.getPath().endsWith(".jem")).keySet()) {
				note(file, folder, here);
			}
			files.putAll(here);
		}
		var waiting = new LinkedHashMap<ModelNames.Model, CompletableFuture<Family>>();
		for (var model : new LinkedHashSet<>(ModelNames.all().values())) {
			model.names().stream().filter(files::containsKey).findFirst()
					.ifPresent(name -> waiting.put(model,
							CompletableFuture.supplyAsync(() -> family(name, model, files.get(name), resources, complain), executor)));
		}
		var families = new LinkedHashMap<ModelNames.Model, Family>();
		waiting.forEach((model, future) -> {
			var family = future.join();
			if (family != null) {
				families.put(model, family);
			}
		});
		return families;
	}

	/** A model may be in a folder with its own name, and its variants have a number behind theirs. */
	private static void note(ResourceLocation file, String folder, Map<String, Map<Integer, ResourceLocation>> into) {
		var path = file.getPath().substring(folder.length(), file.getPath().length() - 4);
		int slash = path.lastIndexOf('/');
		var name = path.substring(slash + 1);
		var numbered = NUMBERED.matcher(name);
		var base = numbered.matches() ? numbered.group(1) : name;
		if (slash < 0 || path.substring(0, slash).equals(base)) {
			into.computeIfAbsent(base, any -> new TreeMap<>()).putIfAbsent(numbered.matches() ? Integer.parseInt(numbered.group(2)) : 1,
					file);
		}
	}

	/** @return null if none of it can be used */
	private static Family family(String name, ModelNames.Model model, Map<Integer, ResourceLocation> files, ResourceManager resources,
			Consumer<String> complain) {
		var variants = new ArrayList<Variant>();
		var numbers = new HashMap<Integer, Integer>();
		var first = files.get(1);
		try {
			variants.add(first == null ? new Variant(name, new Shape(null, -1, List.of()), model, any -> {})
					: variant(name, first, model, resources, complain));
		} catch (RuntimeException | StackOverflowError failure) {
			complain.accept(sorry(first, "and Minecraft's model stays: " + reason(failure)));
			return null;
		}
		files.forEach((number, file) -> {
			if (number != 1) {
				try {
					var variant = variant(name + number, file, model, resources, complain);
					numbers.put(number, variants.size());
					variants.add(variant);
				} catch (RuntimeException | StackOverflowError failure) {
					complain.accept(sorry(file, "and the first model takes its place: " + reason(failure)));
				}
			}
		});
		var any = first == null ? files.values().iterator().next() : first;
		var folder = any.getPath().substring(0, any.getPath().lastIndexOf('/') + 1);
		var properties = any.withPath(folder + name + ".properties");
		Rules rules = null;
		try {
			var text = text(resources, properties);
			if (text != null) {
				rules = Rules.read(text);
			} else if (!numbers.isEmpty()) {
				rules = Rules.any(IntStream.concat(IntStream.of(1), numbers.keySet().stream().mapToInt(i -> i).sorted()).toArray());
			}
		} catch (RuntimeException failure) {
			complain.accept(sorry(properties, "and the first model counts: " + reason(failure)));
		}
		return new Family(variants, numbers, model, rules, folder);
	}

	private static Variant variant(String name, ResourceLocation file, ModelNames.Model model, ResourceManager resources,
			Consumer<String> complain) {
		var folder = file.getPath().substring(0, file.getPath().lastIndexOf('/') + 1);
		Function<String, String> files = other -> text(resources, ResourceLocation.parse(file(other, folder)));
		var complaints = new LinkedHashSet<String>();
		var variant = new Variant(name, Shape.read(text(resources, file), files), model, complaints::add);
		if (!complaints.isEmpty()) {
			complain.accept(sorry(file, "completely: " + String.join("; ", complaints.stream().limit(5).toList())
					+ (complaints.size() > 5 ? " and " + (complaints.size() - 5) + " more" : "")));
		}
		return variant;
	}

	private static String reason(Throwable failure) {
		return failure instanceof Broken || failure.getMessage() == null && !(failure instanceof StackOverflowError) ? failure.getMessage()
				: failure.toString();
	}

	private static String sorry(ResourceLocation file, String what) {
		return "Cannot read " + file + " " + what;
	}

	private static String text(ResourceManager resources, ResourceLocation file) {
		var resource = resources.getResource(file).orElse(null);
		if (resource == null) {
			return null;
		}
		try (var reader = resource.openAsReader()) {
			var text = reader.lines().collect(Collectors.joining("\n"));
			return text.startsWith("\uFEFF") ? text.substring(1) : text;
		} catch (IOException | UncheckedIOException failure) {
			throw new Broken(failure.toString());
		}
	}

	/**
	 * @param folder of the file that names it, with a slash at the end
	 * @return the place in the pack that a name in a file means
	 */
	static String file(String name, String folder) {
		if (name.startsWith("./")) {
			return folder + name.substring(2);
		}
		if (name.startsWith("~/")) {
			return "optifine/" + name.substring(2);
		}
		return name.contains("/") || name.contains(":") ? name : folder + name;
	}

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
				if (field.getType() == ModelPart.class) {
					try {
						field.setAccessible(true);
						var part = (Rig.Holder) field.get(model);
						if (part != null && part.damascium$rig() != null) {
							return part.damascium$rig();
						}
					} catch (IllegalAccessException | RuntimeException locked) {
						// Then another field may tell
					}
				}
			}
		}
		return null;
	}

	public static void begin(Minecraft game) {
		EntityMoment.begin(game);
	}

	/** An entity is about to be drawn. */
	public static void enter(Entity entity, float shadowSize, float shadowOpacity) {
		System.arraycopy(USUAL, 0, AROUND, 0, AROUND.length);
		AROUND[EntityOffsets.SHADOW_SIZE.ordinal()] = shadowSize;
		AROUND[EntityOffsets.SHADOW_OPACITY.ordinal()] = shadowOpacity;
		usualSize = shadowSize;
		current = entity;
		changesAround = null;
	}

	/** Remembers what Minecraft is about to move a model with. */
	public static void note(Model model, Entity entity, float limbSwing, float limbSpeed, float age, float headYaw, float headPitch) {
		noted = active ? ((Rig.Holder) model).damascium$rig() : null;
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
		var rig = active ? ((Rig.Holder) model).damascium$rig() : null;
		var texture = rig == null ? null : rig.texture();
		return texture == null ? usual : texture;
	}

	/** Adds what has another texture than the rest. */
	public static void paint(Model model, LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light) {
		var rig = active ? ((Rig.Holder) model).damascium$rig() : null;
		if (rig != null) {
			rig.drawPainted(model, pose, buffers, light, LivingEntityRenderer.getOverlayCoords(entity, 0), -1);
		}
	}

	static double[] firstMemory() {
		return firstMemory;
	}

	static double[] shared() {
		return shared;
	}

	/** @param renderer what the renderer has for all entities of the kind, before the age and the scale of this one */
	public static float shadowSize(float usual, float renderer) {
		if (changesAround == null) {
			return usual;
		}
		double wanted = AROUND[EntityOffsets.SHADOW_SIZE.ordinal()];
		return wanted != usualSize ? (float) wanted
				: changesAround.shadow() >= 0 && renderer > 0 ? changesAround.shadow() * usual / renderer : usual;
	}

	public static float shadowOpacity(float usual) {
		return changesAround == null ? usual : (float) AROUND[EntityOffsets.SHADOW_OPACITY.ordinal()];
	}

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
