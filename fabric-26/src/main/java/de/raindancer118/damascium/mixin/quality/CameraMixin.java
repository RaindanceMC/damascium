package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.helpers.CameraMotion;
import de.raindancer118.damascium.helpers.PhotoCamera;
import de.raindancer118.damascium.helpers.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The camera can follow a sneaking player at once instead of gliding down over a few ticks, move with the head, come closer and leave the
 * player for a photo.
 */
@Mixin(Camera.class)
abstract class CameraMixin {
	/** Both matrices have to be worked out anew. */
	private static final int DIRTY = 3;

	@Shadow
	private Entity entity;
	@Shadow
	private float eyeHeight;
	@Shadow
	private float eyeHeightOld;
	@Shadow
	private Vec3 position;
	@Shadow
	private boolean detached;
	@Shadow
	private int matrixPropertiesDirty;
	@Shadow
	@Final
	private Quaternionf rotation;
	@Shadow
	@Final
	private Vector3f forwards;
	@Shadow
	@Final
	private Vector3f up;
	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "tick", at = @At("RETURN"))
	private void damascium$sneakAtOnce(CallbackInfo ci) {
		if (Settings.get().instantSneak && entity != null) {
			eyeHeight = entity.getEyeHeight();
			eyeHeightOld = eyeHeight;
		}
	}

	@Inject(method = "update", at = @At("HEAD"))
	private void damascium$zoom(CallbackInfo ci) {
		Zoom.next();
	}

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void damascium$leaveThePlayer(CallbackInfo ci) {
		var photo = PhotoCamera.active();
		if (photo != null) {
			photo.keepTime();
			detached = photo.seesPlayer();
			setRotation(photo.yaw(), photo.pitch());
			photo.tilt(rotation);
			damascium$follow();
			setPosition(photo.place());
		} else if (CameraMotion.next((Camera) (Object) this, entity)) {
			rotation.rotateX(CameraMotion.raise(forwards.y, up.y)).rotateZ(-CameraMotion.roll());
			damascium$follow();
			setPosition(new Vec3(position.x, position.y - CameraMotion.drop(), position.z));
		}
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void damascium$forget(CallbackInfo ci) {
		CameraMotion.forget();
	}

	@Unique
	private void damascium$follow() {
		rotation.transform(0, 0, -1, forwards);
		rotation.transform(0, 1, 0, up);
		rotation.transform(-1, 0, 0, left);
		matrixPropertiesDirty |= DIRTY;
	}
}
