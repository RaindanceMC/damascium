package de.raindancer118.damascium.models;

import java.util.EnumSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/** Makes Minecraft's cubes from the boxes of a pack, so they are drawn like all others. */
final class Boxes {
	/** The order in which Minecraft has the sides of a cube */
	private static final Direction[] SIDES = {Direction.DOWN, Direction.UP, Direction.WEST, Direction.NORTH, Direction.EAST,
		Direction.SOUTH};

	private Boxes() {}

	/** @param x where the piece of the box begins in the part that gets the cube */
	static ModelPart.Cube cube(Shape.Box box, Shape.Piece piece, float x, float y, float z) {
		var sides = EnumSet.noneOf(Direction.class);
		for (var side : SIDES) {
			if (isThere(box, side) && (box.faces() == null || box.faces()[side.get3DDataValue()] != null)) {
				sides.add(side);
			}
		}
		boolean isWrapped = box.faces() == null;
		var from = box.from();
		var size = box.size();
		var grow = box.grow();
		var cube = new ModelPart.Cube((int) Math.floor(box.u()), (int) Math.floor(box.v()), from[0], from[1], from[2], size[0], size[1],
				size[2], grow[0], grow[1], grow[2], isWrapped && piece.mirrorsU, piece.width, piece.height, sides);
		if (!isWrapped) {
			int at = 0;
			for (var side : SIDES) {
				if (sides.contains(side)) {
					cube.polygons[at] = face(cube.polygons[at], box.faces()[side.get3DDataValue()], side, piece);
					at++;
				}
			}
		}
		if (x != 0 || y != 0 || z != 0 || isWrapped && piece.mirrorsV) {
			for (var polygon : cube.polygons) {
				float middle = (polygon.vertices[0].v + polygon.vertices[2].v) / 2;
				for (int i = 0; i < 4; i++) {
					var vertex = polygon.vertices[i];
					polygon.vertices[i] = new ModelPart.Vertex(vertex.pos.x() + x, vertex.pos.y() + y, vertex.pos.z() + z, vertex.u,
							isWrapped && piece.mirrorsV ? 2 * middle - vertex.v : vertex.v);
				}
			}
		}
		return cube;
	}

	/** Boxes without depth have sides nobody can ever see. */
	private static boolean isThere(Shape.Box box, Direction side) {
		int axis = side.getAxis().ordinal();
		int one = (axis + 1) % 3;
		int other = (axis + 2) % 3;
		return box.size()[one] + 2 * box.grow()[one] != 0 && box.size()[other] + 2 * box.grow()[other] != 0;
	}

	private static ModelPart.Polygon face(ModelPart.Polygon known, float[] uv, Direction side, Shape.Piece piece) {
		// On top and below, packs count from the other corner
		boolean isFlat = side.getAxis() == Direction.Axis.Y;
		boolean swapsU = isFlat != piece.mirrorsU;
		boolean swapsV = isFlat != piece.mirrorsV;
		return new ModelPart.Polygon(known.vertices, uv[swapsU ? 2 : 0], uv[swapsV ? 3 : 1], uv[swapsU ? 0 : 2], uv[swapsV ? 1 : 3],
				piece.width, piece.height, false, side);
	}
}
