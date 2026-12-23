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

@Mixin(DataLayer.class)
abstract class DataLayerMixin implements SharedLight {
	@Shadow
	protected byte[] data;
	@Shadow
	private int defaultValue;
	/** What somebody else has as well. */
	@Unique
	private volatile byte[] damascium$shared;

	@Shadow
	public abstract byte[] getData();

	@Override
	public byte[] damascium$bytes() {
		synchronized (this) {
			if (data == null) {
				return defaultValue >= 0 && defaultValue < EVEN.length ? EVEN[defaultValue] : getData().clone();
			}
			return damascium$shared = data;
		}
	}

	@Override
	public void damascium$join(byte[] bytes) {
		if (data != null && data != bytes && Arrays.equals(data, bytes)) {
			synchronized (this) {
				damascium$shared = bytes;
				data = bytes;
			}
		}
	}

	@Override
	public void damascium$note(byte[] bytes) {
		damascium$shared = bytes;
	}

	/** Whoever asks may write, and Minecraft asks before it does. */
	@Inject(method = "getData", at = @At("HEAD"))
	private void damascium$own(CallbackInfoReturnable<byte[]> cir) {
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
		return data == null ? original.call() : SharedLight.layer(damascium$bytes());
	}
}
