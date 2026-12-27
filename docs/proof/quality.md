# The options that cost quality change nothing while they are off

`Preset.MINECRAFT` lists them with the values of a new installation (`PresetTest.aNewInstallationLooksLikeMinecraft`). With these, every hook hands on what it got:

| Option | Hook | with the default |
| --- | --- | --- |
| `shaderResolution` 100 | `ScaledWorld.begin` | returns before anything is bound, `target()` stays null, so everybody gets Minecraft's own target. The same without a shader pack |
| the same | `PostChainMixin` | an effect takes the size it is given instead of the one of the window. Minecraft always gives it the one of the window |
| `atmosphere` none: `sunlight`, `cloudShade`, `sunHaze`, `waterMirror`, `glowingSea`, `plantSway`, `bloom`, `vividness`, `heldLight`, `auroras` 0 | `Mood`, `Overhead`, `Grading` | the terrain gets the program without any of them, no picture is drawn for the sky and none over the finished one. What they do otherwise is in [atmosphere.md](atmosphere.md) |
| `leafDistance` 33 | `Foliage` | no column is filled (`FoliageTest.nothingIsFilledByDefault`), so `Region` hands on the traits it read |
| `grassDistance` 33 | `Foliage` as `meadows` | the same: no column is filled, and `Region` hands on short and tall grass |
| `nearbyThings` 100 | `EntityMixin`, `BlockEntityRenderDispatcherMixin` | the distance is handed on untouched, and Minecraft's own test decides alone. Players are left out at every value |
| `shadowDistance` 33 | `Shadow`, `Terrain.shadowReach` | the reach is that of the pack, everything else is drawn as before |
| `sky`, `sun`, `moon`, `stars`, `vignette`, `rain`, `rainSplashes` | conditions around Minecraft's own calls | the call happens with the same arguments |
| `fog`, `fogStart` 100 | `FogRendererMixin` | returns before anything is set |
| `skyColors`, `biomeColors` | `ClientLevelMixin`, `BiomeTint` | the color of the biomes is handed on |
| `itemFrames`, `paintings`, `armorStands`, `beaconBeams`, `beaconHeight` 0, `enchantingBooks`, `movingPistons`, `playerNames`, `itemFrameNames` | mixins of the renderers | Minecraft's own code decides alone |
| `anyParticles`, `breakingBlocks`, `brokenBlocks`, `hiddenParticles` empty | `ParticleEngineMixin` | nothing is canceled |
| `animations`, `movingWater` and the like | `TickerMixin` | every texture ticks |
| `leaves` 0, `rainReach` 0, `calmDebug` off | `ItemBlockRenderTypesMixin`, `LevelRendererMixin`, `DebugScreenOverlayMixin` | what the graphics say, and fresh lines in every picture |
| `christmasChests` 0 | `SheetsMixin` | Minecraft's own answer whether it is Christmas is handed on |
| `entityModels` on | `EntityModelSetMixin` and those next to it | without a pack that has models, `PackModels.active` is false and every model is the one Minecraft baked, see [models.md](models.md) |
| `zoom` on | `GameRendererMixin`, `MouseHandlerMixin` | without the key `Zoom.factor()` is 1, the field of view and the mouse are handed on |
| `lookedAt`, `gearState`, `effectTimes`, `pickedUp`, `tooltipPictures` off | `Readouts`, `ItemStackMixin` | nothing is drawn or remembered |
| photo mode | `CameraMixin`, `GameRendererMixin` | `PhotoCamera.active()` is null as long as its screen is not open. Among others it reaches no farther than Minecraft's view from behind and stops at the same walls |
| `skinDepth`, `bendingCapes`, `flatItems` off | `PlayerRendererMixin`, `CapeLayerMixin`, `ItemEntityRendererMixin` | the outer layer, the cape and the item are drawn by Minecraft's own call with the same arguments |
| `bushyLeaves`, `fullPetals`, `fluffyWool`, `redstoneSigns` off, `cropShape` 0, `flamesInView` 100 | `BlockModelShaperMixin`, `SpriteSourceListMixin`, `ScreenEffectRendererMixin` | `BlockLooks.dress` hands on the map of models it got, no sprite is added to the atlas, and no quad is changed. With them, only what is drawn changes: shapes to click on, light and what mobs see through stay (`DressTest`). Models of resource packs that are not of Minecraft's three kinds are left alone |
| the key and the row for all extras | `Extras.turnOff` | puts each setting that does not look like Minecraft to the value it has in this table, and keeps the mix in the file. Nothing else is touched (`ExtrasTest`) |
| `nightEyes` 0 | `LightTextureMixin` | `NightEyes.share` is 0, each color of the light map is stored as Minecraft made it, and `NightEyes.next` never asks for another one. With it, darkness of the warden stays dark |
| `cameraLean`, `softLanding`, `idleBreath` 0 | `CameraMixin` | `CameraMotion.next` returns false before anything is measured, the camera stays where Minecraft has put it. It does the same in photo mode, from behind, in bed and for a camera in another creature, and settles within a quarter of a second when a menu opens. What is hit never asks the camera, and what is in the middle of the picture stays there (`CameraMotionTest.theMiddleOfThePictureStaysWhereItIs`). The view matrix and the frustum both come from the turned camera |
| `smoothLids` off | `ChestRendererMixin`, `ShulkerBoxRendererMixin` | the renderer gets back how far open Minecraft says it is. With it closed lids are in the same place to the last bit (`LidsTest`), so the recordings of closed chests stay true |
| `lowHealth` 0 | `GuiMixin` | `HeartRim.draw` returns at once. With it the middle of the picture is not drawn over at all (`HeartRimTest`) |
| `chatSlide` off, `chatHistory` 100, `chatTimes` 0 | `ChatComponentMixin` | `ChatLines.next` is 0 and `ChatLines.dated` hands the message on, 100 lines stay. A time is only put in front of what is shown: the message itself, its signature and the log never have it |
| `crosshair` 0 | `GuiMixin` | `Crosshair.draw` returns false and Minecraft draws its own picture, `Crosshair.moreRoom` adds nothing to the place of the bar below it |
| the row that measures the living world | `Costs` | runs only between "Measure" and the last effect, or until the settings are closed or changed. `Costs.stop` then puts back what the player has chosen, before anything is written to the file |
| `cloudHeight` −72, `instantSneak` off, `adaptiveSync` off, `framesAhead` 0 | `DimensionSpecialEffectsMixin`, `CameraMixin`, `WindowMixin`, `FrameLimit` | the value of the world, the usual movement, the usual interval, `FramePacing` decides (`docs/PROOF.md`, lemmas 12 and 36) |

With a shorter `leafDistance`, leaves in far columns count as blocks that hide what is behind them, for the search as well. Nothing behind them may be missing where they
do not hide it:

- Only models with a face on all six sides are filled, the rest keep their holes (`BlockTraits.coversAllSides`). Water next to them still sees leaves, as in Minecraft.
- A close section reads its neighbours unfilled. Its faces next to a far column are therefore the ones Minecraft has, and the far column has its own face there,
  because it reads close neighbours unfilled, too.
- A far section leaves out faces next to a far neighbour. When that neighbour comes close, its holes would show the gap, so `Landscape.leavesChanged` also rebuilds the
  sections on all six sides. For the few frames between the first and the last of them a gap can show through a hole, as far away as the option says.

**What stays although it is switched off.** These options are for speed and calm, and must not show or hide anything that decides a fight or a life: the fog in water, lava, powder snow and the Nether, of blindness and darkness stays (`FogRendererMixin`
only touches the fog at the end of the view, which it recognizes by the numbers Minecraft calculates for it). So does the red edge that warns of the world border. Players are never farther away than they are. Rain that is not drawn falls, puts out fires
and can be heard. What a server hides from the debug screen (`reducedDebugInfo`) does not appear in the corner either.

**On 26.4.1** the same options stand in other classes, below `mixin/quality` of `fabric-26`:

| Option | Hook | with the default |
| --- | --- | --- |
| `sky`, `sun`, `moon`, `stars`, `rainSplashes` | conditions around Minecraft's own calls (`LevelRendererMixin`, `SkyRendererMixin`, `ClientLevelMixin`) | the call happens with the same arguments |
| `fog`, `fogStart` 100 | `DistanceFog` | nothing is written (`DistanceFogTest.nothingHappensAtFirst`) |
| `skyColors` | `BiomeLayerMixin` | what the biomes make of the color of the dimension is handed on |
| `biomeColors` | `BiomeTint`, `ClientLevelMixin`, `MovingBlockRenderStateMixin` | the color of the biomes is handed on |
| `animations`, `movingWater` and the like | `AnimationStateMixin` | every texture ticks |
| `calmDebug` off | `CalmDebug` | every entry writes into the screen itself |
| `cloudHeight` −72, `instantSneak` off, `adaptiveSync` off | `LevelExtractorMixin`, `CameraMixin`, `MinecraftMixin` | the value of the world, the usual movement, the mode Minecraft chose |
| `christmasChests` 0 | `ChestRendererMixin`, `IsXmasMixin` | what the calendar said when the textures were loaded is handed on. A chest in the inventory is a model of its own, chosen by the date alone, and stays that way |

Two of them needed a second look. Minecraft keeps two kinds of fog apart there: the one at the end of the view, and the one around the player, which is that of water, lava,
the Nether, bosses and effects, but in the overworld also a haze that ends at 1024 blocks, or at 768 in the rain. Without `fog` the first one goes, and the second one only if it ends behind 512
blocks, the farthest view Minecraft has: nothing ever disappears in it (`DistanceFogTest.whatHidesSomethingStays`). With more than 32 chunks that haze would hide what is behind it, and Minecraft has no answer, so its start and its end move away with the end of the
view. There it is then as thick as with 32 chunks, and up to 32 nothing changes (`DistanceFogTest.hazeGrowsWithTheView`). And animated textures are not in the atlas until they are drawn into it for
the first time, with the calls that later move them. So a texture that is to rest does so from its first tick on and not before
(`DetailTest.texturesRestAfterTheirFirstPicture`), or water would be a hole.

**What our own shader pack trades.** Two of its savings change the picture, and both can be switched off:

- *Reuse of shadows* (`SHADOW_PICTURES`, `KeptShadow`) lets one map of the shadows serve several pictures. Shadows of the terrain stay exact, as `shadowModelView` keeps up with the camera. Those of creatures and of leaves in the wind are up to 30 ms
  behind, never more, however many pictures are chosen. The profile "Beautiful" and those above draw the map in every picture.
- *Shader resolution* below 100 % works out fewer pixels. The pack enlarges them with the pictures before, each of which lay a bit beside the others. Standing still, the edges end up as fine as with all pixels. While something moves they are softer.
  The setting is marked as one that costs quality and is off in a new installation.

Colored light (`COLORED_LIGHT`) only takes the hue from the volume. How bright a place is still comes from the light that Minecraft worked out, so nobody sees farther or less far with it.
