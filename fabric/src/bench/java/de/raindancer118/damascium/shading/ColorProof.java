package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** Calculates the picture that is there for every monitor again and compares it with what the graphics card makes of it. */
public final class ColorProof {
	private ColorProof() {
	}

	/** Leaves the picture in the last one of them. */
	public static void compare() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		for (var space : ColorSpace.values()) {
			try (var before = Screenshot.takeScreenshot(target)) {
				target.bindWrite(true);
				space.apply(target.getColorTextureId());
				try (var after = Screenshot.takeScreenshot(target)) {
					System.out.println("COLORS " + space + " " + compare(space, before, after));
				}
			}
		}
	}

	private static String compare(ColorSpace space, NativeImage before, NativeImage after) {
		var rows = space.fromSrgb();
		int most = 0;
		int changed = 0;
		for (int y = 0; y < before.getHeight(); y++) {
			for (int x = 0; x < before.getWidth(); x++) {
				int from = before.getPixelRGBA(x, y);
				int to = after.getPixelRGBA(x, y);
				changed += from == to ? 0 : 1;
				for (int part = 0; part < 3; part++) {
					double light = 0;
					for (int other = 0; other < 3; other++) {
						light += rows[part][other] * straight((from >> 8 * other & 255) / 255.0);
					}
					double wanted = space == ColorSpace.SRGB ? from >> 8 * part & 255 : 255 * bent(space, Math.clamp(light, 0, 1));
					most = Math.max(most, (int) Math.ceil(Math.abs(wanted - (to >> 8 * part & 255)) - 0.5));
				}
			}
		}
		return changed + " pixels changed, at most " + most + " of 255 beside the calculated color";
	}

	private static double straight(double value) {
		return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}

	private static double bent(ColorSpace space, double light) {
		return switch (space) {
			case SRGB, DISPLAY_P3 -> light <= 0.0031308 ? light * 12.92 : 1.055 * Math.pow(light, 1 / 2.4) - 0.055;
			case DCI_P3 -> Math.pow(light, 1 / 2.6);
			case REC2020 -> Math.pow(light, 1 / 2.4);
			case ADOBE_RGB -> Math.pow(light, 256 / 563.0);
		};
	}
}
