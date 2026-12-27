package de.raindancer118.damascium.duel;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import java.lang.reflect.Field;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;

/**
 * Flips every switch of the settings in a small garden and counts the pixels that change: LOADER=fabric-26 tools/duel.sh switches damascium
 * -Dduel.switches=true. Each line says how many differ without touching anything, with the switch flipped, and after it is back.
 */
final class Switches {
	private static final String GARDEN = "execute positioned 1300 200 1000 run ";
	/** Light flickers, that alone changes everything around by this much. */
	private static final int FLICKER = 3;
	private static final BlockPos STONE = new BlockPos(1300, 200, 1006);
	private static final String[] KINDS = {"Water", "Lava", "Fire", "Portals", "Sculk", "Blocks"};
	private static NativeImage before;
	private static int noise;
	private static int changed;
	private static Object usual;

	private Switches() {}

	private static void command(String command) {
		Duel.command(GARDEN + command);
	}

	private static void set(String name, Object value) {
		try {
			Field field = Settings.class.getField(name);
			usual = field.get(Settings.get());
			field.set(Settings.get(), value);
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static void remember() {
		Duel.step(0, () -> Duel.shoot(image -> {
			if (before != null) {
				before.close();
			}
			before = image;
		}));
	}

	/** @param name of the file to save it as, or null */
	private static void compare(String name) {
		Duel.step(0, () -> Duel.shoot(image -> {
			int[] first = before.getPixels();
			int[] second = image.getPixels();
			changed = 0;
			for (int i = 0; i < first.length; i++) {
				changed += isApart(first[i], second[i], 0) || isApart(first[i], second[i], 8) || isApart(first[i], second[i], 16) ? 1 : 0;
			}
			if (name == null) {
				image.close();
			} else {
				Duel.save(image, name);
			}
		}));
	}

	private static boolean isApart(int one, int other, int shift) {
		return Math.abs((one >> shift & 255) - (other >> shift & 255)) > FLICKER;
	}

	private static void view(double seconds, float yaw, float pitch) {
		stand(seconds, "~0.5 ~ ~0.5 " + yaw + " " + pitch);
	}

	/** Nobody flies by himself after touching the ground, and whoever does not falls until then. So he gets there twice. */
	private static void stand(double seconds, String where) {
		Duel.step(0.3, () -> command("tp @a " + where));
		Duel.step(0.3, () -> {
			var player = Minecraft.getInstance().player;
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
		});
		Duel.step(seconds, () -> command("tp @a " + where));
	}

	/** What the terrain is busy with. */
	static String sections() {
		return Engine.current() == null ? "drawn by Minecraft" : Engine.current().statistics();
	}

	/** @param rebuild whether chunks have to be built again to show it */
	private static void check(String name, Object value, boolean rebuild) {
		double patience = rebuild ? 3 : 0.3;
		Runnable built = () -> {
			if (rebuild) {
				Here.rebuild(Minecraft.getInstance());
			}
		};
		int[] flipped = new int[1];
		remember();
		Duel.step(0.3, () -> {});
		compare(null);
		Duel.step(patience, () -> {
			noise = changed;
			set(name, value);
			built.run();
		});
		compare("switch-" + name);
		Duel.step(patience, () -> {
			flipped[0] = changed;
			set(name, usual);
			built.run();
		});
		compare(null);
		Duel.step(0,
				() -> System.out.println("DUEL switch %-16s to %-14s %8d by itself %8d changed %8d afterwards".formatted(name, value, noise,
						flipped[0], changed)));
	}

	private static void check(String name, Object value) {
		check(name, value, false);
	}

	/** Only this kind of texture may move, then the picture changes by itself, and without it it does not. */
	private static void motion(String name) {
		Duel.step(0.5, () -> {});
		remember();
		Duel.step(0.3, () -> {});
		compare(null);
		Duel.step(1.7, () -> {
			noise = changed;
			set(name, true);
		});
		remember();
		Duel.step(0.3, () -> {});
		compare(null);
		Duel.step(0, () -> {
			System.out.println("DUEL switch %-16s %8d while off %8d while on".formatted(name, noise, changed));
			set(name, false);
		});
	}

	private static void count(String name, Object value, Runnable cause, IntSupplier counter) {
		Duel.step(0.3, cause);
		Duel.step(0, () -> {
			changed = counter.getAsInt();
			clearParticles();
			set(name, value);
		});
		Duel.step(0.3, cause);
		Duel.step(0, () -> {
			System.out.println("DUEL switch %-16s to %-14s %8d usual %8d changed".formatted(name, value, changed, counter.getAsInt()));
			clearParticles();
			set(name, usual);
		});
	}

	private static void clearParticles() {
		Minecraft.getInstance().particleEngine.clearParticles();
	}

	/** Since 26.4 there is one number per kind, and all of them at the end. */
	private static int particles() {
		return Integer.parseInt(Minecraft.getInstance().particleEngine.countParticles().replaceAll(".*\\D", ""));
	}

	/** They end with three dots, and nothing else does. */
	private static Button pageButton(ContainerEventHandler parent, int[] skip) {
		for (var child : parent.children()) {
			if (child instanceof Button button && button.getMessage().getString().endsWith(" …") && skip[0]-- == 0) {
				return button;
			}
			if (child instanceof ContainerEventHandler inner) {
				var found = pageButton(inner, skip);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	/** The settings themselves and the pages behind them. */
	private static void screens(Minecraft game) {
		Duel.step(0.5, () -> Here.show(game, new VideoSettingsScreen(null, game, game.options)));
		Duel.step(0, () -> Duel.shoot(image -> Duel.save(image, "screen-settings")));
		for (int page = 0; page < 3; page++) {
			int number = page;
			Duel.step(0.5, () -> {
				Here.show(game, new VideoSettingsScreen(null, game, game.options));
				var button = pageButton(Here.screen(game), new int[] {number});
				if (button == null) {
					System.out.println("DUEL FAILED, no page " + number);
				} else {
					button.onPress(null);
				}
			});
			Duel.step(0, () -> Duel.shoot(image -> Duel.save(image, "screen-page-" + number)));
		}
		Duel.step(0.5, () -> Here.show(game, null));
	}

	static void plan(Minecraft game) {
		Duel.step(1, () -> {
			Here.showHud(game, true);
			command("gamemode creative @a");
			game.options.cloudStatus().set(CloudStatus.OFF);
			game.options.chunkSectionFadeInTime().set(0.0);
			game.options.renderDistance().set(8);
			set("animations", false);
		});
		view(1, 0, 5);
		Duel.step(6, () -> command("forceload add ~-16 ~-16 ~16 ~16"));
		Duel.step(1, () -> {
			command("fill ~-10 ~-3 ~-4 ~10 ~-1 ~12 minecraft:smooth_stone");
			command("fill ~-10 ~ ~11 ~10 ~6 ~11 minecraft:white_concrete");
			command("fill ~-9 ~-1 ~4 ~-6 ~-1 ~6 minecraft:water");
			command("fill ~-9 ~-1 ~8 ~-6 ~-1 ~9 minecraft:lava");
			command("fill ~6 ~-1 ~7 ~8 ~-1 ~9 minecraft:iron_block");
			command("setblock ~7 ~ ~8 minecraft:beacon");
			command("setblock ~3 ~ ~7 minecraft:enchanting_table");
			command("fill ~4 ~ ~5 ~4 ~1 ~5 minecraft:jungle_leaves[persistent=true]");
			command("fill ~7 ~-1 ~3 ~9 ~-1 ~5 minecraft:grass_block");
			command("setblock ~-1 ~ ~10 minecraft:sculk_sensor");
			command("setblock ~1 ~ ~10 minecraft:sculk");
			command("setblock ~3 ~ ~10 minecraft:magma_block");
			command("setblock ~5 ~ ~10 minecraft:nether_portal");
			command("summon minecraft:item_frame ~-5 ~2 ~10 {block_pos:[I;1295,202,1010],Facing:2b,Fixed:1b,Item:{id:\"minecraft:diamond\",count:1,components:{\"minecraft:custom_name\":\"Shiny\"}}}");
			command("summon minecraft:painting ~-2 ~3 ~10 {block_pos:[I;1298,203,1010],facing:2b,variant:\"minecraft:kebab\"}");
			command("summon minecraft:armor_stand ~-2 ~ ~7 {NoGravity:1b,equipment:{head:{id:\"minecraft:diamond_helmet\",count:1}}}");
			command("summon minecraft:pig ~4 ~ ~14 {NoAI:1b,NoGravity:1b,Silent:1b}");
		});
		// The beacon needs four seconds, the note about it ten
		Duel.step(14, () -> {
			var other = new RemotePlayer(game.level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {7}), "Somebody"));
			other.setId(-118);
			other.setPos(1299, 200, 1005);
			game.level.addEntity(other);
		});
		Duel.step(1, () -> command("tick freeze"));
		// The server only tells the client about these when it sends the whole chunk
		Duel.step(1, () -> {
			var block = Blocks.MOVING_PISTON.defaultBlockState();
			game.level.setBlock(STONE, block, 0);
			game.level.setBlockEntity(MovingPistonBlock.newMovingBlockEntity(STONE, block, Blocks.GOLD_BLOCK.defaultBlockState(),
					Direction.DOWN, true, false));
			// Usually the block that was pushed away does that
			Here.changed(game, STONE);
		});
		Duel.step(0, () -> Duel.shoot(image -> Duel.save(image, "switches-garden")));
		for (var name : new String[] {"itemFrames", "paintings", "armorStands", "beaconBeams", "enchantingBooks", "movingPistons",
			"playerNames", "hiddenMobs"}) {
			check(name, false);
		}
		check("biomeColors", false, true);
		check("leafDistance", 0, true);
		for (int corner = 0; corner < 4; corner++) {
			int at = corner;
			Duel.step(0.3, () -> set("corner", at));
			check("coordinates", true);
		}
		Duel.step(0.3, () -> set("cornerShade", false));
		check("frameRate", 2);
		Duel.step(1, () -> {
			command("setblock ~5 ~-1 ~5 minecraft:netherrack");
			command("setblock ~5 ~ ~5 minecraft:fire");
			set("cornerShade", true);
			set("corner", 0);
			set("animations", true);
			for (var kind : KINDS) {
				set("moving" + kind, false);
			}
		});
		for (var kind : KINDS) {
			motion("moving" + kind);
		}
		Duel.step(0.3, () -> {
			set("animations", false);
			for (var kind : KINDS) {
				set("moving" + kind, true);
			}
		});
		stand(1, "~-5 ~0.9 ~7 0 0");
		check("itemFrameNames", false);
		view(1, -40, -60);
		check("beaconHeight", 16);
		view(1, 0, 40);
		Runnable flames = () -> command("particle minecraft:flame ~ ~1 ~4 0.5 0.5 0.5 0 50 force");
		Duel.step(0.2, Switches::clearParticles);
		Duel.step(0.5, () -> command("tick unfreeze"));
		count("anyParticles", false, flames, Switches::particles);
		count("hiddenParticles", "minecraft:flame", flames, Switches::particles);
		count("breakingBlocks", false, () -> {
			for (int i = 0; i < 50; i++) {
				Here.dig(game, STONE.below(), Direction.UP);
			}
		}, Switches::particles);
		count("brokenBlocks", false, () -> game.level.addDestroyBlockEffect(STONE, Blocks.STONE.defaultBlockState()), Switches::particles);
		Duel.step(8, () -> command("weather rain"));
		count("rainSplashes", false, () -> {}, Switches::particles);
		view(1, 0, -5);
		check("rain", false);
		Duel.step(8, () -> command("weather clear"));
		count("systemNotes", false, () -> {
			Here.notes(game).clear();
			SystemToast.add(Here.notes(game), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Switches"),
					Component.literal("Note"));
		}, () -> Here.notes(game).getToast(SystemToast.class, SystemToast.SystemToastId.PERIODIC_NOTIFICATION) == null ? 0 : 1);
		Duel.step(0.5, () -> Here.notes(game).clear());
		for (boolean atOnce : new boolean[] {false, true}) {
			Duel.step(0.13, () -> {
				set("instantSneak", atOnce);
				game.options.keyShift.setDown(true);
			});
			Duel.step(0.5, () -> {
				System.out.println("DUEL switch instantSneak %s, 130 ms after the key the eye is %.3f blocks up".formatted(atOnce,
						Here.camera(game).position().y - game.player.getY()));
				game.options.keyShift.setDown(false);
			});
		}
		Duel.step(1, () -> set("instantSneak", false));
		Duel.step(1, () -> command("tick freeze"));

		// Over the edge, to the forest far below
		stand(6, "~0.5 ~ ~-3 180 40");
		check("fog", false);
		check("fogStart", 20);
		stand(1, "~0.5 ~ ~-3 180 -20");
		check("sky", false);
		// Above the forest the sky is almost the usual one, in the End it is black
		Duel.step(1, () -> command("fillbiome ~-15 ~-15 ~-18 ~15 ~15 ~12 minecraft:the_end"));
		check("skyColors", false);
		Duel.step(1, () -> {
			command("fillbiome ~-15 ~-15 ~-18 ~15 ~15 ~12 minecraft:plains");
			game.options.cloudStatus().set(CloudStatus.FANCY);
		});
		check("cloudHeight", 240);
		Duel.step(1, () -> {
			game.options.cloudStatus().set(CloudStatus.OFF);
			command("time set 1000");
			command("tp @a ~0.5 ~ ~-3 -90 -20");
		});
		check("sun", false);
		Duel.step(2, () -> command("time set 13500"));
		check("moon", false);
		Duel.step(2, () -> {
			command("time set 18000");
			command("tp @a ~0.5 ~ ~-3 0 -60");
		});
		check("stars", false);
		Duel.step(0.5, () -> command("time set 6000"));
		screens(game);
	}
}
