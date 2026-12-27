package de.raindancer118.damascium.models;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import org.joml.Vector3f;

/**
 * What grows on a mooshroom, if a pack has a texture for it. Minecraft draws the block there. An empty texture means that the model of the
 * pack has mushrooms of its own.
 */
public final class Mushrooms {
	/** Where the two crossed planes begin in the block. */
	private static final float EDGE = 0.05f;

	private static final int VERTICES_PER_PLANE = 4;
	/** Minecraft's shaders leave out what has less alpha than that, 0 to 255. */
	private static final int LEAST_ALPHA = 26;

	private static final Model.Simple PLANES = new Model.Simple(planes(), RenderTypes::entityCutout);

	/** null for the one of the block. */
	private static Identifier red;
	private static Identifier brown;
	private static boolean isRedEmpty;
	private static boolean isBrownEmpty;

	private Mushrooms() {}

	/** Looks for the textures of the packs. */
	static void load(ResourceManager resources) {
		red = find("red", resources);
		brown = find("brown", resources);
		isRedEmpty = red != null && isEmpty(red, resources);
		isBrownEmpty = brown != null && isEmpty(brown, resources);
	}

	static void forget() {
		red = brown = null;
	}

	private static Identifier find(String color, ResourceManager resources) {
		var texture = Identifier.withDefaultNamespace("textures/entity/cow/" + color + "_mushroom.png");
		return resources.getResource(texture).isPresent() ? texture : null;
	}

	private static boolean isEmpty(Identifier texture, ResourceManager resources) {
		try (var stream = resources.open(texture); var image = NativeImage.read(stream)) {
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					if ((image.getPixel(x, y) >>> 24) >= LEAST_ALPHA) {
						return false;
					}
				}
			}
			return true;
		} catch (IOException unreadable) {
			return false;
		}
	}

	/** Whether the pack has a texture for this mushroom. */
	public static boolean isChanged(MushroomCow.Variant cow) {
		return (cow == MushroomCow.Variant.RED ? red : brown) != null;
	}

	/** Draws two crossed planes like those of the block, as large as the block. */
	public static void draw(PoseStack pose, SubmitNodeCollector collector, int light, boolean isOutline, int outlineColor,
			MushroomCow.Variant cow, int overlay) {
		boolean isRed = cow == MushroomCow.Variant.RED;
		if (isRed ? isRedEmpty : isBrownEmpty) {
			return;
		}
		var texture = isRed ? red : brown;
		var type = isOutline ? RenderTypes.outline(texture) : PLANES.renderType(texture);
		collector.submitModel(PLANES, Unit.INSTANCE, pose, type, light, overlay, outlineColor);
	}

	/** Two crossed planes. They are lit like the ground, as those of the block are. */
	private static ModelPart planes() {
		var cube = new ModelPart.Cube(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 1, 1, EnumSet.of(Direction.NORTH, Direction.SOUTH));
		cube.polygons[0] = plane(EDGE, 1 - EDGE);
		cube.polygons[1] = plane(1 - EDGE, EDGE);
		return new ModelPart(List.of(cube), Map.of());
	}

	/** @param fromZ where the plane begins, which goes from the left to the right in x */
	private static ModelPart.Polygon plane(float fromZ, float toZ) {
		float scale = ModelPart.Vertex.SCALE_FACTOR;
		var corners = new ModelPart.Vertex[VERTICES_PER_PLANE];
		for (int corner = 0; corner < VERTICES_PER_PLANE; corner++) {
			boolean isRight = corner == 1 || corner == 2;
			boolean isUp = corner >= 2;
			corners[corner] = new ModelPart.Vertex((isRight ? 1 - EDGE : EDGE) * scale, isUp ? scale : 0, (isRight ? toZ : fromZ) * scale,
					isRight ? 1 : 0, isUp ? 0 : 1);
		}
		return new ModelPart.Polygon(corners, new Vector3f(0, 1, 0));
	}
}
