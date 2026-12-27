package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Gives depth to the outer layer of skins, so that hair and jackets are no longer thin as paper. Every pixel of it gets walls down to the
 * skin. They have the color of the pixel all over, so where it is empty, the texture leaves them out by itself. That way all players share
 * one shape that never changes, and nobody has to look at their skins.
 */
public final class SkinDepth {
	/** The part below an outer one that has the walls. */
	private static final String CHILD = "damascium_depth";
	/** So much thicker than Minecraft's outer layer, in pixels of the skin. With more, trousers would stick out of leggings. */
	private static final float THICKER = 0.2F;
	/** Farther away the walls are smaller than a pixel of the window, in blocks. */
	private static final double REACH = 28;
	private static final int SKIN_PIXELS = 64;
	/** Of a skin pixel. The depth buffer can still tell that apart as far as {@link #REACH}. */
	private static final float INSET = 0.04F;

	private SkinDepth() {}

	/** Marks the models of players. Their armor has the same shape, but must not become any thicker. */
	public interface Skin {
		void damascium$setSkin();

		boolean damascium$isSkin();
	}

	/**
	 * To be called before a player is drawn, who shares the model with others.
	 *
	 * @param distance to the camera, squared
	 */
	public static void prepare(PlayerModel model, double distance) {
		if (!((Skin) model).damascium$isSkin()) {
			return;
		}
		boolean isWanted = Settings.get().skinDepth && distance < REACH * REACH;
		show(model.hat, isWanted);
		show(model.jacket, isWanted);
		show(model.leftSleeve, isWanted);
		show(model.rightSleeve, isWanted);
		show(model.leftPants, isWanted);
		show(model.rightPants, isWanted);
	}

	private static void show(ModelPart part, boolean isWanted) {
		var deep = part.children.get(CHILD);
		if (deep == null) {
			// Another mod or a resource pack may have made something else of it
			if (!isWanted || part.cubes.size() != 1 || part.cubes.getFirst().getClass() != ModelPart.Cube.class) {
				return;
			}
			deep = new ModelPart(List.of(deepened(part.cubes.getFirst())), Map.of());
			part.children.put(CHILD, deep);
		}
		part.skipDraw = isWanted;
		deep.visible = isWanted;
	}

	static ModelPart.Cube deepened(ModelPart.Cube flat) {
		float width = flat.maxX - flat.minX;
		float height = flat.maxY - flat.minY;
		float depth = flat.maxZ - flat.minZ;
		var deep = new ModelPart.Cube(0, 0, flat.minX, flat.minY, flat.minZ, width, height, depth, 0, 0, 0, false, SKIN_PIXELS,
				SKIN_PIXELS, EnumSet.allOf(Direction.class));
		var all = new ArrayList<ModelPart.Polygon>();
		for (var side : flat.polygons) {
			var outside = thicker(side, flat);
			all.add(outside);
			addWalls(all, outside, flat);
		}
		deep.polygons = all.toArray(ModelPart.Polygon[]::new);
		return deep;
	}

	/** Moves all corners away from the middle of the cube, the texture stays. */
	private static ModelPart.Polygon thicker(ModelPart.Polygon side, ModelPart.Cube cube) {
		var corners = new ModelPart.Vertex[4];
		for (int i = 0; i < 4; i++) {
			var corner = side.vertices()[i];
			corners[i] = new ModelPart.Vertex(outwards(corner.x(), cube.minX, cube.maxX), outwards(corner.y(), cube.minY, cube.maxY),
					outwards(corner.z(), cube.minZ, cube.maxZ), corner.u(), corner.v());
		}
		return new ModelPart.Polygon(corners, side.normal());
	}

	private static float outwards(float at, float min, float max) {
		return at < (min + max) / 2 ? at - THICKER : at + THICKER;
	}

	/** Around each pixel there are four walls, those of a whole row are one piece. */
	private static void addWalls(List<ModelPart.Polygon> all, ModelPart.Polygon side, ModelPart.Cube cube) {
		// Minecraft puts the texture so that u changes between the first two corners, and v between the next two
		var start = side.vertices()[1];
		var alongU = side.vertices()[0];
		var alongV = side.vertices()[2];
		addWalls(all, side, start, alongU, alongV, cube);
		addWalls(all, side, start, alongV, alongU, cube);
	}

	/** The walls that are {@code along} one edge of the side, one pair for each pixel of the edge {@code across}. */
	private static void addWalls(List<ModelPart.Polygon> all, ModelPart.Polygon side, ModelPart.Vertex start, ModelPart.Vertex along,
			ModelPart.Vertex across, ModelPart.Cube cube) {
		int rows = Math.round(SKIN_PIXELS * (Math.abs(across.u() - start.u()) + Math.abs(across.v() - start.v())));
		var step = at(across).sub(at(start)).div(rows);
		var towards = new Vector3f(step).normalize();
		var away = new Vector3f(towards).negate();
		for (int row = 0; row < rows; row++) {
			float middle = (row + 0.5F) / rows;
			float u = (across.u() - start.u()) * middle;
			float v = (across.v() - start.v()) * middle;
			// The first and the last lie in the plane of the next side, whose own color has to win
			var before = new Vector3f(step).mul(row).fma(row == 0 ? INSET : 0, towards);
			var behind = new Vector3f(step).mul(row + 1).fma(row == rows - 1 ? INSET : 0, away);
			all.add(wall(side, start, along, before, u, v, away, cube));
			all.add(wall(side, start, along, behind, u, v, towards, cube));
		}
	}

	private static ModelPart.Polygon wall(ModelPart.Polygon side, ModelPart.Vertex start, ModelPart.Vertex along, Vector3f at, float u,
			float v, Vector3f normal, ModelPart.Cube cube) {
		var one = at(start).add(at);
		var other = at(along).add(at);
		var corners = new ModelPart.Vertex[] {
			vertex(one, start.u() + u, start.v() + v),
			vertex(other, along.u() + u, along.v() + v),
			vertex(onSkin(other, side.normal(), cube), along.u() + u, along.v() + v),
			vertex(onSkin(one, side.normal(), cube), start.u() + u, start.v() + v)};
		boolean isTurned = facing(corners, normal) > 0 != facing(side.vertices(), side.normal()) > 0;
		if (isTurned) {
			corners = new ModelPart.Vertex[] {corners[3], corners[2], corners[1], corners[0]};
		}
		return new ModelPart.Polygon(corners, normal);
	}

	private static Vector3f at(ModelPart.Vertex corner) {
		return new Vector3f(corner.x(), corner.y(), corner.z());
	}

	private static ModelPart.Vertex vertex(Vector3f place, float u, float v) {
		return new ModelPart.Vertex(place.x, place.y, place.z, u, v);
	}

	/** @return the same place on the layer below, which is as large as the cube says */
	private static Vector3f onSkin(Vector3f place, Vector3fc normal, ModelPart.Cube cube) {
		return new Vector3f(normal.x() == 0 ? place.x : normal.x() < 0 ? cube.minX : cube.maxX,
				normal.y() == 0 ? place.y : normal.y() < 0 ? cube.minY : cube.maxY,
				normal.z() == 0 ? place.z : normal.z() < 0 ? cube.minZ : cube.maxZ);
	}

	/** Positive if the corners go around the normal the one way, negative for the other. */
	static float facing(ModelPart.Vertex[] corners, Vector3fc normal) {
		var first = at(corners[1]).sub(at(corners[0]));
		var second = at(corners[2]).sub(at(corners[1]));
		return first.cross(second).dot(normal);
	}
}
