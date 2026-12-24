package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.sharing.SharedLight;
import java.util.Arrays;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes copies of a layer share its bytes until one of them writes, see {@link SharedLight}. */
@Mixin(DataLayer.class)
abstract class DataLayerMixin implements SharedLight {
	@Shadow
	protected byte[] data;
	@Shadow
	private int defaultValue;
	/** The bytes that somebody else has as well, or null. */
	@Unique
	private volatile byte[] damascium$shared;

	@Shadow
	public abstract byte[] getData();

	@Override
	public byte[] damascium$bytes() {
		synchronized (this) {
			if (data == null) {
				return defaultValue >= 0 && defaultValue < UNIFORM.length ? UNIFORM[defaultValue] : getData().clone();
			}
			damascium$shared = data;
			return data;
		}
	}

	@Override
	public void damascium$adoptIfEqual(byte[] bytes) {
		if (data != null && data != bytes && Arrays.equals(data, bytes)) {
			synchronized (this) {
				damascium$shared = bytes;
				data = bytes;
			}
		}
	}

	@Override
	public void damascium$markShared(byte[] bytes) {
		damascium$shared = bytes;
	}

	/** Whoever asks for the bytes may write into them, and Minecraft itself always asks before it writes. */
	@Inject(method = "getData", at = @At("HEAD"))
	private void damascium$ensureOwned(CallbackInfoReturnable<byte[]> cir) {
		var bytes = data;
		if (bytes != null && bytes == damascium$shared) {
			synchronized (this) {
				data = bytes.clone();
				damascium$shared = null;
			}
		}
	}

	@Inject(method = "fill", at = @At("RETURN"))
	private void damascium$drop(int light, CallbackInfo ci) {
		damascium$shared = null;
	}

	@WrapMethod(method = "copy")
	private DataLayer damascium$copyLater(Operation<DataLayer> original) {
		return data == null ? original.call() : SharedLight.createLayer(damascium$bytes());
	}
}
