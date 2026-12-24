package de.raindancer118.damascium.shading;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/** Leaves out what of the terrain of Distant Horizons is not on the map of the shadow. */
final class DistantFrustum implements IDhApiCullingFrustum {
	private final FrustumIntersection map = new FrustumIntersection();
	private Vec3 camera;
	private int bottom;
	private int top;

	@Override
	public void update(int bottom, int top, DhApiMat4f unused) {
		this.bottom = bottom;
		this.top = top;
		camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
		var world = DistantHorizons.current().pipeline.world;
		map.set(world.shadowProjection.mul(world.shadowView, new Matrix4f()));
	}

	@Override
	public boolean intersects(int x, int z, int width, int detail) {
		float fromX = (float) (x - camera.x);
		float fromZ = (float) (z - camera.z);
		return map.testAab(fromX, (float) (bottom - camera.y), fromZ, fromX + width, (float) (top - camera.y), fromZ + width);
	}
}
