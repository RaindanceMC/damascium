package de.raindancer118.damascium.duel;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Settings;
import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;

/**
 * Flips every switch of the settings in a small garden and counts the pixels that change: tools/duel.sh switches damascium -Dduel.show=true
 * -Dduel.switches=true. Each line says how many differ without touching anything, with the switch flipped, and after it is back.
 */
final class Switches {
	/** Light flickers, that alone changes everything around by this much. */
	private static final int FLICKER = 3;
	private static final List<String> MOVING = List.of("Water", "Lava", "Fire", "Portals", "Sculk", "Blocks");
	private static final BlockPos STONE = new BlockPos(1300, 200, 1006);
	private static NativeImage before;
	private static int noise;
	private static int changed;
	private static Object usual;

	private Switches() {}

	/** Everything as it was before the last {@link #set}. */
	static void reset(String name) {
		set(name, usual);
	}

	static void set(String name, Object value) {
		try {
			Field field = Settings.class.getField(name);
			usual = field.get(Settings.get());
			field.set(Settings.get(), value);
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static NativeImage picture() {
		return Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget());
	}

	private static int differentFrom(NativeImage first) {
		try (var second = picture()) {
			int count = 0;
			for (int y = 0; y < first.getHeight(); y++) {
				for (int x = 0; x < first.getWidth(); x++) {
					int one = first.getPixelRGBA(x, y);
					int other = second.getPixelRGBA(x, y);
					count += one != other && (isApart(one, other, 0) || isApart(one, other, 8) || isApart(one, other, 16)) ? 1 : 0;
				}
			}
			return count;
		}
	}

	private static boolean isApart(int one, int other, int shift) {
		return Math.abs((one >> shift & 255) - (other >> shift & 255)) > FLICKER;
	}

	private static void view(double seconds, float yaw, float pitch) {
		Show.step(seconds, () -> Garden.command("tp @a ~0.5 ~ ~0.5 " + yaw + " " + pitch));
	}

	/** @param rebuild whether chunks have to be built again to show it */
	private static void check(String name, Object value, boolean rebuild) {
		var game = Minecraft.getInstance();
		double patience = rebuild ? 3 : 0.4;
		Show.step(0.4, () -> before = picture());
		Show.step(patience, () -> {
			noise = differentFrom(before);
			set(name, value);
			if (rebuild) {
				game.levelRenderer.allChanged();
			}
		});
		Show.step(0.1, () -> {
			changed = differentFrom(before);
			Output.screenshot("switch-" + name);
		});
		Show.step(patience, () -> {
			set(name, usual);
			if (rebuild) {
				game.levelRenderer.allChanged();
			}
		});
		Show.step(0, () -> {
			System.out.println("SWITCH %-16s to %-14s %8d by itself %8d changed %8d afterwards".formatted(name, value, noise, changed,
					differentFrom(before)));
			before.close();
		});
	}

	private static void check(String name, Object value) {
		check(name, value, false);
	}

	/** Only this kind of texture may move, then the picture changes by itself, and without it it does not. */
	private static void motion(String name) {
		Show.step(0.5, () -> before = picture());
		Show.step(0.3, () -> {
			noise = differentFrom(before);
			before.close();
			set(name, true);
		});
		Show.step(1.7, () -> before = picture());
		Show.step(0.3, () -> {
			System.out.println("SWITCH %-16s %8d while off %8d while on".formatted(name, noise, differentFrom(before)));
			before.close();
			set(name, false);
		});
	}

	private static void count(String name, Object value, Runnable cause, IntSupplier counter) {
		Show.step(0.3, cause);
		Show.step(0, () -> {
			changed = counter.getAsInt();
			clearParticles();
			set(name, value);
		});
		Show.step(0.3, cause);
		Show.step(0, () -> {
			System.out.println("SWITCH %-16s to %-14s %8d usual %8d changed".formatted(name, value, changed, counter.getAsInt()));
			clearParticles();
			set(name, usual);
		});
	}

	private static void clearParticles() {
		var game = Minecraft.getInstance();
		game.particleEngine.setLevel(game.level);
	}

	private static int particles() {
		return Integer.parseInt(Minecraft.getInstance().particleEngine.countParticles());
	}

	static void plan(Minecraft game) {
		plantGarden(game);
		checkThings();
		checkCorner();
		checkMovingTextures();
		checkFromOtherPlaces();
		checkParticles(game);
		checkRain();
		checkNotes(game);
		checkSneaking(game);
		checkSky(game);
		checkVignette();
		checkFramesAhead(game);
	}

	private static void plantGarden(Minecraft game) {
		Show.step(1, () -> {
			Garden.calmDown();
			game.options.cloudStatus().set(CloudStatus.OFF);
			game.options.renderDistance().set(8);
			set("animations", false);
		});
		view(6, 0, 5);
		Show.step(1, () -> {
			Garden.command("fill ~-10 ~-3 ~-4 ~10 ~-1 ~12 minecraft:smooth_stone");
			Garden.command("fill ~-10 ~ ~11 ~10 ~6 ~11 minecraft:white_concrete");
			Garden.command("fill ~-9 ~-1 ~4 ~-6 ~-1 ~6 minecraft:water");
			Garden.command("fill ~-9 ~-1 ~8 ~-6 ~-1 ~9 minecraft:lava");
			Garden.command("fill ~6 ~-1 ~7 ~8 ~-1 ~9 minecraft:iron_block");
			Garden.command("setblock ~7 ~ ~8 minecraft:beacon");
			Garden.command("setblock ~3 ~ ~7 minecraft:enchanting_table");
			Garden.command("fill ~4 ~ ~5 ~4 ~1 ~5 minecraft:jungle_leaves[persistent=true]");
			Garden.command("fill ~7 ~-1 ~3 ~9 ~-1 ~5 minecraft:grass_block");
			Garden.command("setblock ~-1 ~ ~10 minecraft:sculk_sensor");
			Garden.command("setblock ~1 ~ ~10 minecraft:sculk");
			Garden.command("setblock ~3 ~ ~10 minecraft:magma_block");
			Garden.command("setblock ~5 ~ ~10 minecraft:nether_portal");
			Garden.command(
					"summon minecraft:item_frame ~-5 ~2 ~10 {Facing:2b,Fixed:1b,Item:{id:\"minecraft:diamond\",count:1,components:{\"minecraft:custom_name\":'\"Shiny\"'}}}");
			Garden.command("summon minecraft:painting ~-2 ~3 ~10 {facing:2b,variant:\"minecraft:kebab\"}");
			Garden.command(
					"summon minecraft:armor_stand ~-2 ~ ~7 {NoGravity:1b,ArmorItems:[{},{},{},{id:\"minecraft:diamond_helmet\",count:1}]}");
			Garden.command("summon minecraft:pig ~4 ~ ~14 {NoAI:1b,NoGravity:1b,Silent:1b}");
		});
		// The beacon needs four seconds, the note about it ten
		Show.step(14, () -> {
			var other = new RemotePlayer(game.level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {7}), "Somebody"));
			other.setId(-118);
			other.setPos(1299, 200, 1005);
			game.level.addEntity(other);
		});
		Show.step(1, () -> Garden.command("tick freeze"));
		// The server only tells the client about these when it sends the whole chunk
		Show.step(1, () -> {
			var block = Blocks.MOVING_PISTON.defaultBlockState();
			game.level.setBlock(STONE, block, 0);
			game.level.setBlockEntity(MovingPistonBlock.newMovingBlockEntity(STONE, block, Blocks.GOLD_BLOCK.defaultBlockState(),
					Direction.DOWN, true, false));
			// Usually the block that was pushed away does that
			game.levelRenderer.setBlocksDirty(STONE.getX(), STONE.getY(), STONE.getZ(), STONE.getX(), STONE.getY(), STONE.getZ());
		});
		Show.step(0.5, () -> Output.screenshot("switches-garden"));
	}

	private static void checkThings() {
		for (var name : new String[] {"itemFrames", "paintings", "armorStands", "beaconBeams", "enchantingBooks", "movingPistons",
			"playerNames", "hiddenMobs"}) {
			check(name, false);
		}
		check("biomeColors", false, true);
		check("leaves", 1, true);
		check("leafDistance", 0, true);
	}

	private static void checkCorner() {
		for (int corner = 0; corner < 4; corner++) {
			int at = corner;
			Show.step(0.3, () -> set("corner", at));
			check("coordinates", true);
		}
		Show.step(0.3, () -> set("cornerShade", false));
		check("frameRate", 2);
	}

	private static void checkMovingTextures() {
		Show.step(1, () -> {
			Garden.command("setblock ~5 ~-1 ~5 minecraft:netherrack");
			Garden.command("setblock ~5 ~ ~5 minecraft:fire");
			set("cornerShade", true);
			set("corner", 0);
			set("animations", true);
			for (var kind : MOVING) {
				set("moving" + kind, false);
			}
		});
		for (var kind : MOVING) {
			motion("moving" + kind);
		}
		Show.step(0.3, () -> {
			set("animations", false);
			for (var kind : MOVING) {
				set("moving" + kind, true);
			}
		});
	}

	private static void checkFromOtherPlaces() {
		Show.step(1, () -> Garden.command("tp @a ~-5 ~0.9 ~7 0 0"));
		check("itemFrameNames", false);

		view(1, -40, -60);
		check("beaconHeight", 16);
		view(1, 0, 40);
	}

	private static void checkParticles(Minecraft game) {
		Runnable flames = () -> Garden.command("particle minecraft:flame ~ ~1 ~4 0.5 0.5 0.5 0 50 force");
		Show.step(0.2, Switches::clearParticles);
		Show.step(0.5, () -> Garden.command("tick unfreeze"));
		count("anyParticles", false, flames, Switches::particles);
		count("hiddenParticles", "minecraft:flame", flames, Switches::particles);
		count("breakingBlocks", false, () -> {
			for (int i = 0; i < 50; i++) {
				game.particleEngine.crack(STONE.below(), Direction.UP);
			}
		}, Switches::particles);
		count("brokenBlocks", false, () -> game.particleEngine.destroy(STONE, Blocks.STONE.defaultBlockState()), Switches::particles);
	}

	private static void checkRain() {
		Show.step(8, () -> Garden.command("weather rain"));
		count("rainSplashes", false, () -> {}, Switches::particles);
		view(1, 0, -5);
		check("rain", false);
		check("rainReach", 1);
		Show.step(8, () -> Garden.command("weather clear"));
	}

	private static void checkNotes(Minecraft game) {
		count("systemNotes", false, () -> {
			game.getToasts().clear();
			SystemToast.add(game.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Switches"),
					Component.literal("Note"));
		}, () -> game.getToasts().getToast(SystemToast.class, SystemToast.SystemToastId.PERIODIC_NOTIFICATION) == null ? 0 : 1);
		Show.step(0.5, () -> game.getToasts().clear());
	}

	private static void checkSneaking(Minecraft game) {
		for (boolean atOnce : new boolean[] {false, true}) {
			Show.step(0.13, () -> {
				set("instantSneak", atOnce);
				game.options.keyShift.setDown(true);
			});
			Show.step(0.5, () -> {
				System.out.println("SWITCH instantSneak %s, 130 ms after the key the eye is %.3f blocks up".formatted(atOnce,
						game.gameRenderer.getMainCamera().getPosition().y - game.player.getY()));
				game.options.keyShift.setDown(false);
			});
		}
		Show.step(1, () -> set("instantSneak", false));
		Show.step(1, () -> Garden.command("tick freeze"));
	}

	/** Looks over the edge, to the jungle far below, and then up. */
	private static void checkSky(Minecraft game) {
		Show.step(6, () -> Garden.command("tp @a ~0.5 ~ ~-3 180 40"));
		check("fog", false);
		check("fogStart", 20);
		Show.step(1, () -> Garden.command("tp @a ~0.5 ~ ~-3 180 -20"));
		check("sky", false);
		// Above the jungle the sky is almost the usual one, in the End it is black
		Show.step(1, () -> Garden.command("fillbiome ~-15 ~-15 ~-18 ~15 ~15 ~12 minecraft:the_end"));
		check("skyColors", false);
		Show.step(1, () -> {
			Garden.command("fillbiome ~-15 ~-15 ~-18 ~15 ~15 ~12 minecraft:plains");
			game.options.cloudStatus().set(CloudStatus.FANCY);
		});
		check("cloudHeight", 240);
		Show.step(1, () -> {
			game.options.cloudStatus().set(CloudStatus.OFF);
			Garden.command("time set 1000");
			Garden.command("tp @a ~0.5 ~ ~-3 -90 -20");
		});
		check("sun", false);
		Show.step(2, () -> Garden.command("time set 13500"));
		check("moon", false);
		Show.step(2, () -> {
			Garden.command("time set 18000");
			Garden.command("tp @a ~0.5 ~ ~-3 0 -60");
		});
		check("stars", false);
	}

	private static void checkVignette() {
		// The corners get dark in dark places, and night vision shows them
		Show.step(8, () -> {
			Garden.command("fill ~-5 ~30 ~-5 ~5 ~36 ~5 minecraft:smooth_stone hollow");
			Garden.command("effect give @a minecraft:night_vision infinite 0 true");
			Garden.command("tp @a ~0.5 ~31 ~0.5 0 20");
		});
		check("vignette", false);
		Show.step(1, () -> {
			Garden.command("effect clear @a");
			Garden.command("tp @a ~0.5 ~ ~0.5 0 5");
		});
		Show.step(1, () -> Garden.command("time set 6000"));
	}

	private static void checkFramesAhead(Minecraft game) {
		for (int ahead : new int[] {0, 1, 3}) {
			Show.step(2, () -> set("framesAhead", ahead));
			Show.step(0, () -> System.out.println("SWITCH framesAhead " + ahead + ", " + game.getFps() + " FPS"));
		}
		Show.step(0.5, () -> {
			set("framesAhead", 0);
			set("animations", true);
			Garden.command("tick unfreeze");
		});
	}

}
